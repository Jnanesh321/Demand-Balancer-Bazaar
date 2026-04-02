package com.mgu.market;

import org.bukkit.scheduler.BukkitRunnable;

public final class MarketScheduler extends BukkitRunnable {

    private final MarketManager manager;

    public MarketScheduler(MarketManager manager) {
        this.manager = manager;
    }

    @Override
    public void run() {
        manager.runCycle();
    }
}