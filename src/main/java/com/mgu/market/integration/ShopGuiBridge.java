package com.mgu.market.integration;

import com.mgu.market.MarketManager;
import com.mgu.market.api.MarketAPI;
import com.mgu.market.events.PriceUpdateEvent;
import java.io.File;
import java.io.FilenameFilter;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.EventExecutor;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class ShopGuiBridge implements Listener {

    private final JavaPlugin plugin;
    private final MarketAPI marketAPI;
    private final EventExecutor postExecutor = (ignored, event) -> handlePostTransaction(event);

    private Class<?> postEventClass;
    private Class<?> shopItemClass;
    private Class<?> shopTransactionResultClass;
    private Class<?> shopGuiPlusApiClass;
    private Class<?> shopManagerClass;
    private Class<?> shopClass;

    private Method shopItemGetId;
    private Method shopItemGetItem;
    private Method shopItemSetBuyPrice;
    private Method shopItemSetSellPrice;
    private Method postGetResult;
    private Method resultGetShopItem;
    private Method resultGetPlayer;
    private Method resultGetAmount;
    private Method resultGetShopAction;
    private Method resultGetResultType;
    private Method getShopManagerMethod;
    private Method shopManagerGetShops;
    private Method shopGetShopItems;

    private final boolean enabled;
    private final Map<String, Double> shopGuiConfiguredPrices = new HashMap<>();
    private File shopGuiShopsDir;
    private long shopsDirLastModified = -1;
    private static final FilenameFilter YAML_FILES = (dir, name) -> name != null &&
            (name.toLowerCase(Locale.ROOT).endsWith(".yml") || name.toLowerCase(Locale.ROOT).endsWith(".yaml"));

    public ShopGuiBridge(JavaPlugin plugin, MarketAPI marketAPI) {
        this.plugin = plugin;
        this.marketAPI = marketAPI;
        this.enabled = initialize();
    }
    private boolean initialize() {
        try {
            postEventClass = resolveFirstClass("net.brcdev.shopgui.event.ShopPostTransactionEvent", "net.brcdev.shopgui.event.ShopPreTransactionEvent");
            shopItemClass = Class.forName("net.brcdev.shopgui.shop.item.ShopItem");
            shopTransactionResultClass = Class.forName("net.brcdev.shopgui.shop.ShopTransactionResult");
            shopGuiPlusApiClass = Class.forName("net.brcdev.shopgui.ShopGuiPlusApi");
            shopManagerClass = Class.forName("net.brcdev.shopgui.shop.ShopManager");
            shopClass = Class.forName("net.brcdev.shopgui.shop.Shop");

            shopItemGetId = resolveMethod(shopItemClass, "getId", "getItemId", "getName");
            shopItemGetItem = resolveMethod(shopItemClass, "getItem", "getItemStack");
            shopItemSetBuyPrice = shopItemClass.getMethod("setBuyPrice", double.class);
            shopItemSetSellPrice = shopItemClass.getMethod("setSellPrice", double.class);

            postGetResult = resolveMethod(postEventClass, "getResult", "getTransactionResult");

            resultGetShopItem = resolveMethod(shopTransactionResultClass, "getShopItem", "getItem");
            resultGetPlayer = resolveMethod(shopTransactionResultClass, "getPlayer", "getWhoClicked");
            resultGetAmount = resolveMethod(shopTransactionResultClass, "getAmount", "getItemAmount");
            resultGetShopAction = resolveMethod(shopTransactionResultClass, "getShopAction", "getAction");
            resultGetResultType = resolveMethod(shopTransactionResultClass, "getResult", "getResultType", "getTransactionResultType");

            try {
                getShopManagerMethod = shopGuiPlusApiClass.getMethod("getShopManager");
            } catch (NoSuchMethodException e) {
                Method getPlugin = shopGuiPlusApiClass.getMethod("getPlugin");
                Object pluginObj = getPlugin.invoke(null);
                getShopManagerMethod = pluginObj.getClass().getMethod("getShopManager");
            }
            
            shopManagerGetShops = shopManagerClass.getMethod("getShops");
            shopGetShopItems = shopClass.getMethod("getShopItems");

            registerEvent(postEventClass, EventPriority.MONITOR, postExecutor);
            plugin.getLogger().info("ShopGUI Bridge Registered: " + postEventClass.getSimpleName());
            discoverShopGuiPriceDirectory();
            return true;
        } catch (ClassNotFoundException ex) {
            plugin.getLogger().warning("ShopGUIPlus is not available; dynamic pricing bridge is disabled.");
            return false;
        } catch (ReflectiveOperationException ex) {
            plugin.getLogger().log(Level.WARNING, "Failed to initialize ShopGUIPlus bridge.", ex);
            return false;
        }
    }

    private void handlePostTransaction(Event event) {
        if (!enabled) {
            return;
        }
        try {
            Object result = postGetResult.invoke(event);
            if (result == null) {
                return;
            }
            Object shopItem = resultGetShopItem.invoke(result);
            ItemStack itemStack = (ItemStack) shopItemGetItem.invoke(shopItem);
            String materialName = itemStack == null || itemStack.getType() == null ? "unknown" : itemStack.getType().name();
            plugin.getLogger().info("DEBUG: Detected ShopGUI Transaction for " + materialName);
            Object resultType = resultGetResultType.invoke(result);
            String resultTypeName = resultType instanceof Enum<?> ? ((Enum<?>) resultType).name() : resultType == null ? "null" : resultType.toString();
            if (resultTypeName == null || (!resultTypeName.toUpperCase(Locale.ROOT).contains("SUCCESS") && !resultTypeName.toUpperCase(Locale.ROOT).contains("OK") && !resultTypeName.toUpperCase(Locale.ROOT).contains("COMPLETED"))) {
                return;
            }
            String marketId = mapToMarketId(shopItem, itemStack);
            if (marketId == null) {
                marketId = normalizeMaterialName(materialName);
            }
            plugin.getLogger().info("ShopGUI transaction material=" + materialName + " normalizedId=" + marketId + " status=" + resultTypeName);
            if (marketId == null || !marketAPI.hasItem(marketId)) {
                return;
            }
            Player player = (Player) resultGetPlayer.invoke(result);
            if (player == null) {
                return;
            }
            Enum<?> action = (Enum<?>) resultGetShopAction.invoke(result);
            if (action == null && postEventClass.isInstance(event)) {
                action = (Enum<?>) invokeAccessor(resultGetShopAction, event, "getShopAction", "getAction");
            }
            String actionName = action.name();
            Number requested = (Number) resultGetAmount.invoke(result);
            int amount = Math.max(1, requested == null ? 1 : requested.intValue());
            plugin.getLogger().info("ShopGUI transaction action=" + actionName + " amount=" + amount + " player=" + player.getName());
            MarketManager manager = MarketManager.getInstance();
            if (isBuyAction(actionName)) {
                if (manager != null) {
                    manager.recordBuy(player.getUniqueId(), marketId, amount);
                } else {
                    marketAPI.recordBuy(player.getUniqueId(), marketId, amount);
                }
            } else if (isSellAction(actionName)) {
                if (manager != null) {
                    manager.recordSell(player.getUniqueId(), marketId, amount);
                } else {
                    marketAPI.recordSell(player.getUniqueId(), marketId, amount);
                }
            }
        } catch (ReflectiveOperationException | ClassCastException ex) {
            plugin.getLogger().log(Level.WARNING, "Unable to record ShopGUI transaction.", ex);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "Unexpected ShopGUI post-transaction error.", ex);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPriceUpdate(PriceUpdateEvent event) {
        Bukkit.getLogger().info("Applying bazaar prices after delay");
        Bukkit.getScheduler().runTaskLater(plugin, this::applyBazaarPrices, 40L);
    }

    public void applyBazaarPrices() {
        if (!enabled || shopManagerGetShops == null) {
            return;
        }
        refreshShopGuiPrices();
        try {
            Object shopManager = getShopManager();
            if (shopManager == null) {
                return;
            }
            Collection<?> shops = (Collection<?>) shopManagerGetShops.invoke(shopManager);
            if (shops == null) {
                return;
            }
            boolean updated = false;
            for (Object shop : shops) {
                if (shop == null) {
                    continue;
                }
                List<?> items = (List<?>) shopGetShopItems.invoke(shop);
                if (items == null) {
                    continue;
                }
                for (Object shopItem : items) {
                    if (shopItem == null) {
                        continue;
                    }
                    String marketId = mapToMarketId(shopItem);
                    if (marketId == null || !marketAPI.hasItem(marketId)) {
                        continue;
                    }
                    double price = marketAPI.getPrice(marketId);
                    Double configuredPrice = getConfiguredShopGuiPrice(marketId);
                    if ((price <= 0 || Double.isNaN(price)) && configuredPrice != null) {
                        price = configuredPrice;
                        marketAPI.setPrice(marketId, price);
                        Bukkit.getLogger().info("ShopGUI configured price applied for " + marketId + " -> " + price);
                    }
                    if (configuredPrice != null && price > 0 && Math.abs(price - configuredPrice) > 0.001D) {
                        Bukkit.getLogger().info("Bazaar price differs from ShopGUI definition for " + marketId + " (" + price + " vs " + configuredPrice + ")");
                    }
                    if (price <= 0) {
                        continue;
                    }
                    
                    double roundedBuy = Math.round(price * 100.0) / 100.0;
                    double roundedSell = Math.round((price * 0.8) * 100.0) / 100.0;
                    
                    shopItemSetBuyPrice.invoke(shopItem, roundedBuy);
                    shopItemSetSellPrice.invoke(shopItem, roundedSell);
                    Bukkit.getLogger().info("Updated " + marketId + " → " + roundedBuy);
                    updated = true;
                }
            }
            Bukkit.getLogger().info("ShopGUI prices refreshed");
            if (updated) {
                Bukkit.getLogger().info("ShopGUI sync completed for current Bazaar values.");
            }
            Bukkit.getLogger().info("Refreshing shop GUI for players");
            for (Player player : Bukkit.getOnlinePlayers()) {
                InventoryView view = player.getOpenInventory();
                if (view == null) {
                    continue;
                }
                String title = view.getTitle();
                if (title == null || !title.toLowerCase(Locale.ROOT).contains("shop")) {
                    continue;
                }
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, () -> player.performCommand("shop"), 5L);
            }
        } catch (ReflectiveOperationException ex) {
            plugin.getLogger().log(Level.WARNING, "Unable to sync ShopGUI items after Bazaar cycle.", ex);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "Unexpected error while refreshing ShopGUI prices.", ex);
        }
    }

    private void discoverShopGuiPriceDirectory() {
        Plugin shopGuiPlugin = plugin.getServer().getPluginManager().getPlugin("ShopGUIPlus");
        if (shopGuiPlugin == null) {
            plugin.getLogger().info("ShopGUIPlus plugin not detected; price overrides will remain Bazaar-driven.");
            return;
        }
        File shopsFolder = new File(shopGuiPlugin.getDataFolder(), "shops");
        if (!shopsFolder.isDirectory()) {
            plugin.getLogger().warning("ShopGUIPlus shops directory missing: " + shopsFolder.getAbsolutePath());
            return;
        }
        this.shopGuiShopsDir = shopsFolder;
        refreshShopGuiPrices();
    }

    private void refreshShopGuiPrices() {
        if (shopGuiShopsDir == null || !shopGuiShopsDir.isDirectory()) {
            return;
        }
        long modified = shopGuiShopsDir.lastModified();
        if (modified == shopsDirLastModified) {
            return;
        }
        shopsDirLastModified = modified;
        Map<String, Double> loaded = new HashMap<>();
        File[] shopFiles = shopGuiShopsDir.listFiles(YAML_FILES);
        if (shopFiles == null) {
            shopGuiConfiguredPrices.clear();
            return;
        }
        for (File shopFile : shopFiles) {
            try {
                FileConfiguration configuration = YamlConfiguration.loadConfiguration(shopFile);
                for (String shopKey : configuration.getKeys(false)) {
                    ConfigurationSection section = configuration.getConfigurationSection(shopKey);
                    if (section == null) {
                        continue;
                    }
                    ConfigurationSection items = section.getConfigurationSection("items");
                    if (items == null) {
                        continue;
                    }
                    for (String itemKey : items.getKeys(false)) {
                        ConfigurationSection itemSection = items.getConfigurationSection(itemKey);
                        if (itemSection == null) {
                            continue;
                        }
                        double buyPrice = itemSection.getDouble("buyPrice", -1D);
                        if (buyPrice <= 0) {
                            continue;
                        }
                        String normalized = normalizeShopId(itemKey);
                        if (normalized == null) {
                            continue;
                        }
                        loaded.put(normalized, buyPrice);
                    }
                }
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.WARNING, "Unable to parse ShopGUIPlus shop file " + shopFile.getName(), ex);
            }
        }
        shopGuiConfiguredPrices.clear();
        shopGuiConfiguredPrices.putAll(loaded);
        Bukkit.getLogger().info("Loaded " + shopGuiConfiguredPrices.size() + " ShopGUI configured prices.");
    }

    private Double getConfiguredShopGuiPrice(String marketId) {
        if (marketId == null) {
            return null;
        }
        return shopGuiConfiguredPrices.get(marketId);
    }

    private Object getShopManager() throws ReflectiveOperationException {
        if (getShopManagerMethod == null) {
            return null;
        }
        if (getShopManagerMethod.getDeclaringClass().equals(shopGuiPlusApiClass)) {
            return getShopManagerMethod.invoke(null);
        } else {
            Method getPlugin = shopGuiPlusApiClass.getMethod("getPlugin");
            Object pluginObj = getPlugin.invoke(null);
            return getShopManagerMethod.invoke(pluginObj);
        }
    }

    private String mapToMarketId(Object shopItem) throws ReflectiveOperationException {
        return mapToMarketId(shopItem, null);
    }

    private String mapToMarketId(Object shopItem, ItemStack itemStack) throws ReflectiveOperationException {
        if (shopItem == null) {
            return null;
        }
        String rawId = (String) shopItemGetId.invoke(shopItem);
        if (rawId != null && !rawId.isBlank()) {
            return normalizeShopId(rawId);
        }
        ItemStack resolved = itemStack;
        if (resolved == null) {
            resolved = (ItemStack) shopItemGetItem.invoke(shopItem);
        }
        if (resolved == null) {
            return null;
        }
        Material material = resolved.getType();
        if (material == null) {
            return null;
        }
        return normalizeShopId(material.name());
    }

    private static String normalizeShopId(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw.trim().toLowerCase(Locale.ROOT);
        if (cleaned.isEmpty()) {
            return null;
        }
        return cleaned.replace("_", "");
    }

    private static String normalizeMaterialName(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (raw.toUpperCase(Locale.ROOT)) {
            case "SUGAR_CANE" -> "sugarcane";
            case "DIAMOND" -> "diamond";
            default -> normalizeShopId(raw);
        };
    }

    private static boolean isBuyAction(String action) {
        return "BUY".equals(action);
    }

    private static boolean isSellAction(String action) {
        return "SELL".equals(action) || "SELL_ALL".equals(action);
    }

    @SuppressWarnings("unchecked")
    private void registerEvent(Class<?> eventClass, EventPriority priority, EventExecutor executor) {
        PluginManager pluginManager = plugin.getServer().getPluginManager();
        pluginManager.registerEvent((Class<? extends Event>) eventClass, this, priority, executor, plugin, true);
    }

    private Class<?> resolveFirstClass(String... classNames) throws ClassNotFoundException {
        ClassNotFoundException lastException = null;
        for (String className : classNames) {
            try {
                return Class.forName(className);
            } catch (ClassNotFoundException e) {
                lastException = e;
            }
        }
        throw lastException;
    }

    private Method resolveMethod(Class<?> clazz, String... methodNames) throws NoSuchMethodException {
        NoSuchMethodException lastException = null;
        for (String methodName : methodNames) {
            try {
                return clazz.getMethod(methodName);
            } catch (NoSuchMethodException e) {
                lastException = e;
            }
        }
        throw lastException;
    }

    private Object invokeAccessor(Method method, Event event, String... methodNames) throws ReflectiveOperationException {
        if (method != null) {
            return method.invoke(event);
        }
        ReflectiveOperationException lastException = new NoSuchMethodException("No method found");
        for (String methodName : methodNames) {
            try {
                return event.getClass().getMethod(methodName).invoke(event);
            } catch (ReflectiveOperationException e) {
                lastException = e;
            }
        }
        throw lastException;
    }
}