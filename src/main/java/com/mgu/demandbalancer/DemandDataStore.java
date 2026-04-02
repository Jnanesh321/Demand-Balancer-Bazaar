package com.mgu.demandbalancer;

import java.io.File;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.logging.Level;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class DemandDataStore {

    public record HourBucket(int buys, int sells) {
        public HourBucket addBuy(int amount) {
            return new HourBucket(buys + Math.max(0, amount), sells);
        }

        public HourBucket addSell(int amount) {
            return new HourBucket(buys, sells + Math.max(0, amount));
        }
    }

    private final JavaPlugin plugin;
    private final Clock clock;
    private final File dataFile;

    private final Map<String, NavigableMap<Long, HourBucket>> bucketsByItem = new HashMap<>();
    private final Map<String, Double> multipliersByItem = new HashMap<>();

    public DemandDataStore(JavaPlugin plugin, Clock clock) {
        this.plugin = plugin;
        this.clock = clock;
        this.dataFile = new File(plugin.getDataFolder(), "demand-data.yml");
    }

    public synchronized void recordBuy(String itemId, int amount) {
        record(itemId, amount, true);
    }

    public synchronized void recordSell(String itemId, int amount) {
        record(itemId, amount, false);
    }

    public synchronized Map<String, NavigableMap<Long, HourBucket>> snapshotBuckets() {
        Map<String, NavigableMap<Long, HourBucket>> copy = new HashMap<>();
        for (Map.Entry<String, NavigableMap<Long, HourBucket>> entry : bucketsByItem.entrySet()) {
            copy.put(entry.getKey(), new TreeMap<>(entry.getValue()));
        }
        return copy;
    }

    public synchronized double getMultiplier(String itemId) {
        String id = normalize(itemId);
        return multipliersByItem.getOrDefault(id, 1.0D);
    }

    public synchronized void setMultiplier(String itemId, double multiplier) {
        String id = normalize(itemId);
        if (id.isBlank() || Double.isNaN(multiplier) || Double.isInfinite(multiplier)) {
            return;
        }
        multipliersByItem.put(id, multiplier);
    }

    public synchronized Map<String, Double> snapshotMultipliers() {
        return Map.copyOf(multipliersByItem);
    }

    public synchronized HourBucket getBucket(String itemId, long epochHour) {
        String id = normalize(itemId);
        NavigableMap<Long, HourBucket> perHour = bucketsByItem.get(id);
        if (perHour == null) {
            return null;
        }
        return perHour.get(epochHour);
    }

    public synchronized void pruneOlderThanHours(int historyHours) {
        long cutoff = currentEpochHour() - Math.max(1, historyHours) - 2;
        for (NavigableMap<Long, HourBucket> map : bucketsByItem.values()) {
            map.headMap(cutoff, false).clear();
        }
    }

    public long currentEpochHour() {
        Instant now = clock.instant().atZone(ZoneOffset.UTC).truncatedTo(ChronoUnit.HOURS).toInstant();
        return now.getEpochSecond() / 3600L;
    }

    public synchronized void load() {
        if (!dataFile.exists()) {
            return;
        }
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(dataFile);

        multipliersByItem.clear();
        bucketsByItem.clear();

        ConfigurationSection multipliers = cfg.getConfigurationSection("multipliers");
        if (multipliers != null) {
            for (String rawId : multipliers.getKeys(false)) {
                double value = multipliers.getDouble(rawId, 1.0D);
                multipliersByItem.put(normalize(rawId), value);
            }
        }

        ConfigurationSection buckets = cfg.getConfigurationSection("buckets");
        if (buckets != null) {
            for (String rawId : buckets.getKeys(false)) {
                ConfigurationSection perItem = buckets.getConfigurationSection(rawId);
                if (perItem == null) {
                    continue;
                }
                NavigableMap<Long, HourBucket> perHour = new TreeMap<>();
                for (String hourKey : perItem.getKeys(false)) {
                    try {
                        long epochHour = Long.parseLong(hourKey);
                        int buys = perItem.getInt(hourKey + ".buys", 0);
                        int sells = perItem.getInt(hourKey + ".sells", 0);
                        perHour.put(epochHour, new HourBucket(buys, sells));
                    } catch (NumberFormatException ignored) {
                        // ignore invalid keys
                    }
                }
                bucketsByItem.put(normalize(rawId), perHour);
            }
        }
    }

    public synchronized void save() {
        if (!ensureDataFile()) {
            return;
        }
        FileConfiguration cfg = new YamlConfiguration();

        ConfigurationSection multipliers = cfg.createSection("multipliers");
        for (Map.Entry<String, Double> entry : multipliersByItem.entrySet()) {
            multipliers.set(entry.getKey(), entry.getValue());
        }

        ConfigurationSection buckets = cfg.createSection("buckets");
        for (Map.Entry<String, NavigableMap<Long, HourBucket>> entry : bucketsByItem.entrySet()) {
            ConfigurationSection perItem = buckets.createSection(entry.getKey());
            for (Map.Entry<Long, HourBucket> hourEntry : entry.getValue().entrySet()) {
                String hourKey = String.valueOf(hourEntry.getKey());
                perItem.set(hourKey + ".buys", hourEntry.getValue().buys());
                perItem.set(hourKey + ".sells", hourEntry.getValue().sells());
            }
        }

        try {
            cfg.save(dataFile);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Unable to save demand data.", ex);
        }
    }

    private void record(String itemId, int amount, boolean buy) {
        if (amount <= 0) {
            return;
        }
        String id = normalize(itemId);
        if (id.isBlank()) {
            return;
        }
        long hour = currentEpochHour();
        NavigableMap<Long, HourBucket> perHour = bucketsByItem.computeIfAbsent(id, k -> new TreeMap<>());
        HourBucket current = perHour.getOrDefault(hour, new HourBucket(0, 0));
        perHour.put(hour, buy ? current.addBuy(amount) : current.addSell(amount));
    }

    private boolean ensureDataFile() {
        if (dataFile.exists()) {
            return true;
        }
        File parent = dataFile.getParentFile();
        if (!parent.exists() && !parent.mkdirs()) {
            plugin.getLogger().warning("Unable to create plugin data folder.");
            return false;
        }
        try {
            return dataFile.createNewFile();
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Unable to create demand-data.yml.", ex);
            return false;
        }
    }

    public static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        String cleaned = raw.trim().toLowerCase(Locale.ROOT);
        int namespaceIndex = cleaned.lastIndexOf(':');
        if (namespaceIndex >= 0 && namespaceIndex + 1 < cleaned.length()) {
            cleaned = cleaned.substring(namespaceIndex + 1);
        }
        return cleaned.replace("_", "").replace("-", "").replace(" ", "").replace(".", "");
    }
}

