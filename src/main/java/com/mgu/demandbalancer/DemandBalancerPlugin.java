package com.mgu.demandbalancer;

import java.time.Clock;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import com.mgu.demandbalancer.commands.DemandBalancerCommand;
import org.bukkit.plugin.java.JavaPlugin;
import com.mgu.demandbalancer.shopgui.ShopGuiPlusBridge;

public final class DemandBalancerPlugin extends JavaPlugin {

    private DemandDataStore demandDataStore;
    private ShopGuiPlusBridge shopGuiPlusBridge;
    private HourlyBalancerTask balancerTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        int intervalMinutes = getConfig().getInt("interval-minutes", 60);
        boolean debug = getConfig().getBoolean("debug", false);

        this.demandDataStore = new DemandDataStore(this, Clock.systemDefaultZone());
        demandDataStore.load();

        this.shopGuiPlusBridge = new ShopGuiPlusBridge(this, demandDataStore);
        shopGuiPlusBridge.register();

        this.balancerTask = new HourlyBalancerTask(this, demandDataStore, shopGuiPlusBridge);
        
        long intervalTicks = 20L * 60L * intervalMinutes;
        balancerTask.runTaskTimer(this, intervalTicks, intervalTicks);

        DemandBalancerCommand executor = new DemandBalancerCommand(this, demandDataStore, shopGuiPlusBridge, balancerTask);
        PluginCommand cmd = getCommand("demandbalancer");
        if (cmd != null) {
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        getLogger().info("DemandBalancer v3.0.6 enabled. Interval=" + intervalMinutes + "m"
                + " ShopGUIPlus=" + (shopGuiPlusBridge.isEnabled() ? "hooked" : "waiting")
                + (debug ? " (debug)" : ""));
        
        // Start a task to check per-minute if ShopGUI is missing, to auto-reconnect
        Bukkit.getScheduler().runTaskTimer(this, () -> shopGuiPlusBridge.initialize(), 20L * 30L, 20L * 60L);
    }

    @Override
    public void onDisable() {
        if (demandDataStore != null) {
            demandDataStore.save();
        }
        Bukkit.getScheduler().cancelTasks(this);
    }

    public DemandDataStore getDemandDataStore() {
        return demandDataStore;
    }

    public ShopGuiPlusBridge getShopGuiPlusBridge() {
        return shopGuiPlusBridge;
    }

    public HourlyBalancerTask getBalancerTask() {
        return balancerTask;
    }
    
    public void reloadPlugin() {
        reloadConfig();
        if (demandDataStore != null) {
            demandDataStore.load();
        }
        if (shopGuiPlusBridge != null) {
            shopGuiPlusBridge.reloadBasePrices();
        }
    }
    
    public void savePlugin() {
        getConfig();
        saveConfig();
        if (demandDataStore != null) {
            demandDataStore.save();
        }
    }
}
