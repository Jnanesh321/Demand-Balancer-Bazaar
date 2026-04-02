package com.mgu.demandbalancer.shopgui;

import com.mgu.demandbalancer.DemandDataStore;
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
import org.bukkit.event.EventPriority;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.EventExecutor;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public final class ShopGuiPlusBridge {

    private static final FilenameFilter YAML_FILES = (dir, name) -> name != null &&
            (name.toLowerCase(Locale.ROOT).endsWith(".yml") || name.toLowerCase(Locale.ROOT).endsWith(".yaml"));

    private final JavaPlugin plugin;
    private final DemandDataStore store;
    private final EventExecutor executor = (ignored, event) -> onTransactionEvent(event);

    private boolean enabled;
    private boolean pricingApiReady;
    private boolean shopGuiPresent;
    private boolean notifiedMissing;

    // Reflection cache
    private Class<?> preTransactionEventClass;
    private Class<?> transactionResultClass;
    private Class<?> shopItemClass;
    private Method eventGetResult;
    private Method resultGetResultType;
    private Method resultGetShopAction;
    private Method resultGetAmount;
    private Method resultGetPlayer;
    private Method resultGetShopItem;
    private Method shopItemGetId;
    private Method shopItemGetItem;
    private Method shopItemSetBuyPrice;
    private Method shopItemSetSellPrice;
    private Method shopItemGetShop;
    private Class<?> shopGuiPlusApiClass;
    private Class<?> shopManagerClass;
    private Class<?> shopClass;
    private Method shopGetId;
    private Method getShopManagerMethod;
    private Method shopManagerGetShops;
    private Method shopGetShopItems;

    private final Map<String, Double> configuredBaseBuyPrices = new HashMap<>();
    private final Map<String, Double> configuredBaseSellPrices = new HashMap<>();
    private File shopGuiShopsDir;
    private long shopsDirLastModified = -1;

    public ShopGuiPlusBridge(JavaPlugin plugin, DemandDataStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void initialize() {
        if (enabled && pricingApiReady) return;

        Plugin shopGuiPlus = Bukkit.getPluginManager().getPlugin("ShopGUIPlus");
        if (shopGuiPlus == null || !shopGuiPlus.isEnabled()) {
            if (!notifiedMissing) {
                plugin.getLogger().warning("ShopGUIPlus not present yet; bridge waiting...");
                notifiedMissing = true;
            }
            return;
        }

        try {
            if (!enabled) enabled = doInitializeTransactionHook();
            if (!pricingApiReady) {
                pricingApiReady = doInitializePricingBridge(shopGuiPlus);
                shopGuiPresent = pricingApiReady;
            }
            if (enabled || pricingApiReady) {
                plugin.getLogger().info("Successfully hooked ShopGUIPlus v" + shopGuiPlus.getDescription().getVersion());
            }
        } catch (Throwable t) {
            plugin.getLogger().log(Level.SEVERE, "Reflection failed for ShopGUIPlus.", t);
        }
    }

    private boolean doInitializeTransactionHook() {
        try {
            Class<?> post = resolveFirstClass("net.brcdev.shopgui.event.ShopPostTransactionEvent");
            Class<?> pre = resolveFirstClass("net.brcdev.shopgui.event.ShopPreTransactionEvent");
            preTransactionEventClass = post != null ? post : pre;
            if (preTransactionEventClass == null) return false;

            try {
                transactionResultClass = Class.forName("net.brcdev.shopgui.shop.ShopTransactionResult");
                eventGetResult = resolveMethod(preTransactionEventClass, "getResult", "getTransactionResult");
            } catch (ClassNotFoundException e) {
                transactionResultClass = preTransactionEventClass;
                eventGetResult = null;
            }

            shopItemClass = Class.forName("net.brcdev.shopgui.shop.item.ShopItem");
            resultGetResultType = resolveMethod(transactionResultClass, "getResult", "getResultType", "getTransactionResultType");
            resultGetShopAction = resolveMethod(transactionResultClass, "getShopAction", "getAction", "getShopTransactionAction");
            resultGetAmount = resolveMethod(transactionResultClass, "getAmount", "getItemAmount", "getCount");
            resultGetPlayer = resolveMethod(transactionResultClass, "getPlayer", "getWhoClicked");
            resultGetShopItem = resolveMethod(transactionResultClass, "getShopItem", "getItem");
            shopItemGetId = resolveMethod(shopItemClass, "getId", "getItemId", "getName");
            shopItemGetItem = resolveMethod(shopItemClass, "getItem", "getItemStack");

            registerEvent(preTransactionEventClass, EventPriority.MONITOR, executor);
            if (pre != null && pre != post) registerEvent(pre, EventPriority.MONITOR, executor);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private boolean doInitializePricingBridge(Plugin shopGuiPlus) {
        try {
            shopGuiPlusApiClass = Class.forName("net.brcdev.shopgui.ShopGuiPlusApi");
            shopManagerClass = Class.forName("net.brcdev.shopgui.shop.ShopManager");
            shopClass = Class.forName("net.brcdev.shopgui.shop.Shop");
            shopItemClass = Class.forName("net.brcdev.shopgui.shop.item.ShopItem");

            shopItemSetBuyPrice = shopItemClass.getMethod("setBuyPrice", double.class);
            shopItemSetSellPrice = shopItemClass.getMethod("setSellPrice", double.class);
            shopItemGetShop = resolveMethod(shopItemClass, "getShop");
            shopGetId = resolveMethod(shopClass, "getId", "getName");

            try {
                getShopManagerMethod = shopGuiPlusApiClass.getMethod("getShopManager");
            } catch (NoSuchMethodException e) {
                Method getPlugin = shopGuiPlusApiClass.getMethod("getPlugin");
                Object shopGuiInst = getPlugin.invoke(null);
                getShopManagerMethod = shopGuiInst.getClass().getMethod("getShopManager");
            }
            
            shopManagerGetShops = shopManagerClass.getMethod("getShops");
            shopGetShopItems = shopClass.getMethod("getShopItems");
            
            shopGuiShopsDir = new File(shopGuiPlus.getDataFolder(), "shops");
            refreshConfiguredBasePrices();
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    public void register() { initialize(); }

    public void reloadBasePrices() {
        if (!shopGuiPresent) initialize();
        if (shopGuiPresent) refreshConfiguredBasePrices();
    }

    public Double getBaseBuyPrice(String itemId) {
        if (!shopGuiPresent) {
            initialize();
            if (!shopGuiPresent) return null;
        }
        refreshConfiguredBasePrices();
        return configuredBaseBuyPrices.get(DemandDataStore.normalize(itemId));
    }

    public void applyMultipliers(Map<String, Double> multipliers) {
        if (!pricingApiReady) {
            initialize();
            if (!pricingApiReady) return;
        }
        refreshConfiguredBasePrices();

        double sellLevel = plugin.getConfig().getDouble("sell-price-factor", 0.80);
        boolean debug = plugin.getConfig().getBoolean("debug", false);

        try {
            Object shopManager = getShopManager();
            if (shopManager == null) return;
            Collection<?> shops = (Collection<?>) shopManagerGetShops.invoke(shopManager);
            if (shops == null) return;

            int updatedCount = 0;
            for (Object shop : shops) {
                if (shop == null) continue;
                String shopId = DemandDataStore.normalize(String.valueOf(shopGetId.invoke(shop)));
                List<?> items = (List<?>) shopGetShopItems.invoke(shop);
                if (items == null) continue;

                for (Object shopItem : items) {
                    if (shopItem == null) continue;
                    String itemId = resolveItemId(shopItem, null);
                    if (itemId == null) continue;

                    double multiplier = multipliers.getOrDefault(itemId, 1.0);
                    Double baseBuy = configuredBaseBuyPrices.get(shopId + ":" + itemId);
                    if (baseBuy == null) baseBuy = configuredBaseBuyPrices.get(itemId);
                    Double baseSell = configuredBaseSellPrices.get(shopId + ":" + itemId);
                    if (baseSell == null) baseSell = configuredBaseSellPrices.get(itemId);

                    if (baseBuy != null && baseBuy > 0) {
                        double liveBuy = Math.round(baseBuy * multiplier * 100.0) / 100.0;
                        double liveSell = baseSell != null && baseSell > 0 ? Math.round(baseSell * multiplier * 100.0) / 100.0 : Math.round(liveBuy * sellLevel * 100.0) / 100.0;

                        shopItemSetBuyPrice.invoke(shopItem, liveBuy);
                        if (baseSell == null || baseSell >= 0) shopItemSetSellPrice.invoke(shopItem, liveSell);
                        updatedCount++;
                    }
                }
            }
            if (debug && updatedCount > 0) plugin.getLogger().info("Updated " + updatedCount + " shop prices.");
            refreshOpenShops();
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "Error applying multipliers.", ex);
        }
    }

    private void onTransactionEvent(Event event) {
        boolean debug = plugin.getConfig().getBoolean("debug", false);
        try {
            if (debug) plugin.getLogger().info("[DemandBalancer DBG] Caught ShopGUI+ event: " + event.getClass().getSimpleName());
            
            Object result = eventGetResult == null ? event : eventGetResult.invoke(event);
            if (result == null) {
                if (debug) plugin.getLogger().info("[DemandBalancer DBG] Result object is null.");
                return;
            }

            Object resultType = invokeAccessor(resultGetResultType, result, "getResult", "getResultType", "getTransactionResultType");
            String resultName = resultType instanceof Enum<?> ? ((Enum<?>) resultType).name() : String.valueOf(resultType);
            if (debug) plugin.getLogger().info("[DemandBalancer DBG] Transaction Result: " + resultName);

            if (!isSuccessfulResult(resultName, event)) return;

            Object actionObj = invokeAccessor(resultGetShopAction, result, "getShopAction", "getAction");
            String action = actionObj instanceof Enum<?> ? ((Enum<?>) actionObj).name() : String.valueOf(actionObj);
            if (debug) plugin.getLogger().info("[DemandBalancer DBG] Action: " + action);

            Object amountObj = invokeAccessor(resultGetAmount, result, "getAmount", "getItemAmount");
            int amount = amountObj instanceof Number ? ((Number) amountObj).intValue() : 1;

            Object shopItem = invokeAccessor(resultGetShopItem, result, "getShopItem", "getItem");
            String itemId = resolveItemId(shopItem, null);
            if (itemId == null) {
                if (debug) plugin.getLogger().info("[DemandBalancer DBG] Could not resolve Item ID.");
                return;
            }

            if (isBuyAction(action)) {
                store.recordBuy(itemId, amount);
                if (debug) plugin.getLogger().info("[DemandBalancer DBG] Recorded BUY for " + itemId + " x" + amount);
            } else if (isSellAction(action)) {
                store.recordSell(itemId, amount);
                if (debug) plugin.getLogger().info("[DemandBalancer DBG] Recorded SELL for " + itemId + " x" + amount);
            } else if (debug) {
                plugin.getLogger().info("[DemandBalancer DBG] Ignored action " + action);
            }
        } catch (Exception ex) {
            if (debug) plugin.getLogger().log(Level.WARNING, "[DemandBalancer DBG] Transaction extraction error.", ex);
        }
    }

    private void refreshConfiguredBasePrices() {
        if (shopGuiShopsDir == null || !shopGuiShopsDir.isDirectory()) return;
        long mod = shopGuiShopsDir.lastModified();
        if (mod == shopsDirLastModified) return;
        shopsDirLastModified = mod;
        configuredBaseBuyPrices.clear();
        configuredBaseSellPrices.clear();
        File[] files = shopGuiShopsDir.listFiles(YAML_FILES);
        if (files == null) return;
        for (File f : files) {
            try {
                FileConfiguration c = YamlConfiguration.loadConfiguration(f);
                for (String sk : c.getKeys(false)) {
                    ConfigurationSection sec = c.getConfigurationSection(sk);
                    if (sec == null) continue;
                    ConfigurationSection items = sec.getConfigurationSection("items");
                    if (items == null) continue;
                    String ns = DemandDataStore.normalize(sk);
                    for (String ik : items.getKeys(false)) {
                        ConfigurationSection isec = items.getConfigurationSection(ik);
                        if (isec == null) continue;
                        double b = isec.getDouble("buyPrice", -1);
                        double s = isec.getDouble("sellPrice", -1);
                        String ni = DemandDataStore.normalize(ik);
                        if (b > 0) {
                            configuredBaseBuyPrices.put(ns + ":" + ni, b);
                            configuredBaseSellPrices.put(ns + ":" + ni, s);
                            configuredBaseBuyPrices.putIfAbsent(ni, b);
                            configuredBaseSellPrices.putIfAbsent(ni, s);
                        }
                    }
                }
            } catch (Exception e) {}
        }
    }

    private Object getShopManager() throws Exception {
        if (getShopManagerMethod.getDeclaringClass().equals(shopGuiPlusApiClass)) return getShopManagerMethod.invoke(null);
        Method getPlugin = shopGuiPlusApiClass.getMethod("getPlugin");
        return getShopManagerMethod.invoke(getPlugin.invoke(null));
    }

    private String resolveItemId(Object shopItem, ItemStack fallback) throws Exception {
        if (shopItem == null) return fallback == null ? null : DemandDataStore.normalize(fallback.getType().name());
        Object id = invokeAccessor(shopItemGetId, shopItem, "getId", "getItemId", "getName");
        if (id != null && !String.valueOf(id).isBlank()) return DemandDataStore.normalize(String.valueOf(id));
        Object st = invokeAccessor(shopItemGetItem, shopItem, "getItem", "getItemStack");
        if (st instanceof ItemStack s) return DemandDataStore.normalize(s.getType().name());
        return null;
    }

    private void refreshOpenShops() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            try {
                String t = "";
                try {
                    t = String.valueOf(p.getOpenInventory().getClass().getMethod("title").invoke(p.getOpenInventory())).toLowerCase(Locale.ROOT);
                } catch (Exception e) {
                    t = p.getOpenInventory().getTitle().toLowerCase(Locale.ROOT);
                }
                if (t.contains("shop")) {
                    p.closeInventory();
                    Bukkit.getScheduler().runTaskLater(plugin, () -> p.performCommand("shop"), 5L);
                }
            } catch (Exception ignored) {}
        }
    }

    private static boolean isSuccessfulResult(String r, Event e) {
        if (r == null || "null".equalsIgnoreCase(r)) return e != null && e.getClass().getSimpleName().toLowerCase(Locale.ROOT).contains("post");
        String n = r.toUpperCase(Locale.ROOT);
        return n.contains("SUCCESS") || n.contains("ALLOW") || n.contains("OK") || n.contains("COMPLETED");
    }

    private static boolean isBuyAction(String a) {
        if (a == null) return false;
        String n = a.toUpperCase(Locale.ROOT);
        return n.contains("BUY") || n.contains("PURCHASE");
    }

    private static boolean isSellAction(String a) {
        if (a == null) return false;
        String n = a.toUpperCase(Locale.ROOT);
        return n.contains("SELL");
    }

    private static Class<?> resolveFirstClass(String... cs) {
        for (String c : cs) { try { return Class.forName(c); } catch (Exception ignored) {} }
        return null;
    }

    private static Method resolveMethod(Class<?> o, String... ns) {
        if (o == null) return null;
        for (String n : ns) { try { Method m = o.getMethod(n); m.setAccessible(true); return m; } catch (Exception ignored) {} }
        return null;
    }

    private Object invokeAccessor(Method m, Object t, String... fs) throws Exception {
        if (t == null) return null;
        if (m != null) { try { return m.invoke(t); } catch (Exception ignored) {} }
        Method d = resolveMethod(t.getClass(), fs);
        return d == null ? null : d.invoke(t);
    }

    private void registerEvent(Class<?> ec, EventPriority p, EventExecutor ex) {
        Bukkit.getPluginManager().registerEvent((Class<? extends Event>) ec, new org.bukkit.event.Listener() {}, p, ex, plugin, true);
    }
}
