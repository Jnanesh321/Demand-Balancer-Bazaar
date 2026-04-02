package com.mgu.market;

import com.mgu.market.api.MarketAPI;
import com.mgu.market.commands.BazaarCommand;
import com.mgu.market.integration.ShopGuiBridge;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public final class MarketPlugin extends JavaPlugin {

    private MarketManager manager;
    private MarketScheduler scheduler;
    private BazaarCommand bazaarCommand;
    private ShopGuiBridge shopGuiBridge;

    @Override
    public void onEnable() {
        manager = new MarketManager(this);
        manager.load();

        scheduler = new MarketScheduler(manager);
        scheduler.runTaskTimer(this, 0L, 20L * 60 * 60);

        shopGuiBridge = new ShopGuiBridge(this, manager);
        getServer().getPluginManager().registerEvents(shopGuiBridge, this);
        Bukkit.getLogger().info("ShopGUI Bridge Registered");
        Bukkit.getLogger().info("DemandBalancer v3.0.2 LOADED");
        shopGuiBridge.applyBazaarPrices();

        getServer().getServicesManager().register(MarketAPI.class, manager, this, ServicePriority.Normal);

        bazaarCommand = new BazaarCommand(this, manager);
        PluginCommand bazaar = getCommand("bazaar");
        if (bazaar != null) {
            bazaar.setExecutor(bazaarCommand);
            bazaar.setTabCompleter(bazaarCommand);
        }
    }

    public ShopGuiBridge getShopGuiBridge() {
        return shopGuiBridge;
    }

    @Override
    public void onDisable() {
        if (scheduler != null) {
            scheduler.cancel();
        }
        if (manager != null) {
            manager.saveData();
        }
    }
}