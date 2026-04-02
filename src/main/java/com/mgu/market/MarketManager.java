package com.mgu.market;

import com.mgu.market.api.MarketAPI;
import com.mgu.market.events.PriceUpdateEvent;
import com.mgu.market.events.TradeRecordEvent;
import com.mgu.market.events.TradeType;
import java.io.File;
import java.io.IOException;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class MarketManager implements MarketAPI {

    private static MarketManager instance;

    private final JavaPlugin plugin;
    private final Map<String, MarketItem> items = new LinkedHashMap<>();
    private final Map<String, MarketStats> statsByItem = new ConcurrentHashMap<>();
    private final Set<String> missingItemsWarned = new HashSet<>();
    private final File dataFile;
    private DemandCalculator calculator;
    private AnnouncementService announcementService;
    private int tradeCapPerPlayer;
    private int historyLength;
    private double sensitivity;
    private double maxChangePercent;
    private double announceThreshold;
    private boolean debugMode;

    public MarketManager(JavaPlugin plugin) {
        instance = this;
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "market-data.yml");
    }

    public static MarketManager getInstance() {
        return instance;
    }

    public void load() {
        plugin.saveDefaultConfig();
        statsByItem.clear();
        missingItemsWarned.clear();
        FileConfiguration config = plugin.getConfig();
        this.sensitivity = config.getDouble("sensitivity", 2.0);
        this.maxChangePercent = config.getDouble("max-change-percent", 15.0);
        this.announceThreshold = config.getDouble("announce-threshold", 5.0);
        this.tradeCapPerPlayer = Math.max(1, config.getInt("trade-cap-per-player", 1500));
        this.historyLength = Math.max(1, config.getInt("history-length", 24));
        String prefix = config.getString("announcement-prefix", "&b[Bazaar]");
        loadItems(config.getConfigurationSection("items"));
        this.calculator = new DemandCalculator(sensitivity, maxChangePercent);
        this.announcementService = new AnnouncementService(prefix, announceThreshold);
        loadPersistedData();
        plugin.getLogger().info(MessageFormat.format("Loaded {0} market items.", items.size()));
    }

    public Collection<MarketItem> getItems() {
        return List.copyOf(items.values());
    }

    public MarketStats.MarketStatsSnapshot snapshotStats(String itemId) {
        MarketStats stats = statsByItem.get(normalize(itemId));
        return stats == null ? new MarketStats.MarketStatsSnapshot(0, 0, 0, 0) : stats.snapshot();
    }

    public void resetStats() {
        statsByItem.values().forEach(MarketStats::reset);
    }

    @Override
    public double getPrice(String itemId) {
        MarketItem item = findItem(itemId);
        return item == null ? 0D : item.getCurrentPrice();
    }

    @Override
    public boolean hasItem(String itemId) {
        return findItem(itemId) != null;
    }

    @Override
    public void setPrice(String itemId, double value) {
        MarketItem item = ensureItem(itemId);
        double oldPrice = item.getCurrentPrice();
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return;
        }
        double changePercent = oldPrice == 0 ? 0 : ((value - oldPrice) / oldPrice) * 100D;
        item.updatePrice(value, changePercent);
        saveData();
    }

    @Override
    public void recordBuy(UUID player, String itemId, int amount) {
        record(player, itemId, amount, true);
    }

    @Override
    public void recordSell(UUID player, String itemId, int amount) {
        record(player, itemId, amount, false);
    }

    public MarketItem findItem(String itemId) {
        if (itemId == null) {
            return null;
        }
        return items.get(normalize(itemId));
    }

    public void saveData() {
        if (!ensureDataFile()) {
            return;
        }
        FileConfiguration data = new YamlConfiguration();
        ConfigurationSection root = data.createSection("items");
        for (MarketItem item : items.values()) {
            ConfigurationSection section = root.createSection(item.getId());
            section.set("current-price", item.getCurrentPrice());
            section.set("last-change-percent", item.getLastChangePercent());
            section.set("trend", item.getTrend().name());
            section.set("price-history", item.getPriceHistory());
        }
        try {
            data.save(dataFile);
        } catch (IOException ex) {
            plugin.getLogger().warning("Unable to persist market data: " + ex.getMessage());
        }
    }

    public synchronized void runCycle() {
        List<MarketItem> snapshot = new ArrayList<>(items.values());
        if (snapshot.isEmpty()) {
            saveData();
            resetStats();
            return;
        }
        for (MarketItem item : snapshot) {
            MarketStats stats = statsByItem.computeIfAbsent(item.getId(), key -> new MarketStats());
            MarketStats.MarketStatsSnapshot statsSnapshot = stats.snapshot();
            double oldPrice = item.getCurrentPrice();
            double demandValue = statsSnapshot.uniqueBuyers() * 2.0 + statsSnapshot.totalBought()
                    - (statsSnapshot.uniqueSellers() * 2.0 + statsSnapshot.totalSold());
            double totalVolume = Math.max(1, statsSnapshot.totalBought() + statsSnapshot.totalSold());
            double newPrice = calculator.calculateNewPrice(item, statsSnapshot);
            double changePercent = oldPrice == 0 ? 0 : ((newPrice - oldPrice) / oldPrice) * 100D;
            item.updatePrice(newPrice, changePercent);
            if (announcementService != null) {
                announcementService.announceIfSignificant(item, changePercent);
            }
            PriceUpdateEvent event = new PriceUpdateEvent(item, oldPrice, newPrice, changePercent,
                    statsSnapshot, demandValue, totalVolume);
            Bukkit.getPluginManager().callEvent(event);
            if (debugMode) {
                plugin.getLogger().info(String.format(
                    "Bazaar Debug: %s demand=%.2f volume=%d change=%+.2f%%",
                    item.getId(), demandValue, (int) totalVolume, changePercent));
            }
        }
        saveData();
        resetStats();
    }

    public void setDebugMode(boolean debugMode) {
        this.debugMode = debugMode;
        plugin.getLogger().info("Bazaar debug mode " + (debugMode ? "enabled" : "disabled") + ".");
    }

    public boolean isDebugMode() {
        return debugMode;
    }

    private void loadItems(ConfigurationSection section) {
        items.clear();
        if (section == null) {
            plugin.getLogger().warning("No market item definitions were found in the config.");
            return;
        }
        for (String raw : section.getKeys(false)) {
            ConfigurationSection entry = section.getConfigurationSection(raw);
            if (entry == null) {
                continue;
            }
            String displayName = entry.getString("display-name");
            double minPrice = entry.getDouble("min-price", 1D);
            double maxPrice = entry.getDouble("max-price", Math.max(minPrice, 100D));
            double startPrice = entry.getDouble("start-price", Math.min(maxPrice, (minPrice + maxPrice) / 2D));
            MarketItem item = new MarketItem(raw, displayName, startPrice, minPrice, maxPrice, historyLength);
            items.put(item.getId(), item);
        }
    }

    private void loadPersistedData() {
        if (!ensureDataFile()) {
            return;
        }
        FileConfiguration persisted = YamlConfiguration.loadConfiguration(dataFile);
        ConfigurationSection section = persisted.getConfigurationSection("items");
        if (section == null) {
            return;
        }
        for (String raw : section.getKeys(false)) {
            MarketItem item = items.get(normalize(raw));
            if (item == null) {
                item = createFallbackItem(raw);
            }
            ConfigurationSection entry = section.getConfigurationSection(raw);
            if (entry == null) {
                continue;
            }
            double price = entry.getDouble("current-price", item.getCurrentPrice());
            double lastPercent = entry.getDouble("last-change-percent", item.getLastChangePercent());
            item.updatePrice(price, lastPercent);
            item.loadHistory(entry.getDoubleList("price-history"));
        }
    }

    private void record(UUID player, String itemId, int amount, boolean buy) {
        if (amount <= 0) {
            return;
        }
        MarketItem item = ensureItem(itemId);
        String normalized = item.getId();
        MarketStats stats = statsByItem.computeIfAbsent(normalized, key -> new MarketStats());
        int applied = buy ? stats.recordBuy(player, amount, tradeCapPerPlayer) : stats.recordSell(player, amount, tradeCapPerPlayer);
        if (applied > 0) {
            TradeType type = buy ? TradeType.BUY : TradeType.SELL;
            Bukkit.getPluginManager().callEvent(new TradeRecordEvent(player, normalized, amount, applied, type));
            if (debugMode) {
                plugin.getLogger().info(MessageFormat.format(
                        "Bazaar Debug: {0} {1} {2} units (recorded {3}, cap {4})",
                        type.name().toLowerCase(Locale.ROOT), normalized, amount, applied, tradeCapPerPlayer));
            }
        }
        if (applied < amount) {
            plugin.getLogger().fine(MessageFormat.format("Trade cap reached for {0}: requested {1} recorded {2}", normalized, amount, applied));
        }
    }

    private MarketItem ensureItem(String rawId) {
        String normalized = normalize(rawId);
        MarketItem existing = items.get(normalized);
        if (existing != null) {
            return existing;
        }
        if (missingItemsWarned.add(normalized)) {
            plugin.getLogger().warning("Market item " + rawId + " is not configured; a fallback profile was created.");
        }
        MarketItem fallback = new MarketItem(rawId, rawId, 1D, 0.5D, 1000D, historyLength);
        items.put(fallback.getId(), fallback);
        return fallback;
    }

    private MarketItem createFallbackItem(String rawId) {
        String normalized = normalize(rawId);
        if (items.containsKey(normalized)) {
            return items.get(normalized);
        }
        MarketItem fallback = new MarketItem(rawId, rawId, 1D, 0.5D, 1000D, historyLength);
        items.put(normalize(rawId), fallback);
        return fallback;
    }

    private boolean ensureDataFile() {
        if (dataFile.exists()) {
            return true;
        }
        File parent = dataFile.getParentFile();
        if (!parent.exists() && !parent.mkdirs()) {
            plugin.getLogger().warning("Unable to create market data folder.");
            return false;
        }
        try {
            return dataFile.createNewFile();
        } catch (IOException ex) {
            plugin.getLogger().warning("Unable to create market data file: " + ex.getMessage());
            return false;
        }
    }

    private static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().toLowerCase(Locale.ROOT);
    }
}