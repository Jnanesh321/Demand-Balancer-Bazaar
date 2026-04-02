package com.mgu.demandbalancer;

import com.mgu.demandbalancer.shopgui.ShopGuiPlusBridge;
import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.logging.Level;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

public final class HourlyBalancerTask extends BukkitRunnable {

    private final JavaPlugin plugin;
    private final DemandDataStore store;
    private final ShopGuiPlusBridge shopGui;

    public HourlyBalancerTask(JavaPlugin plugin, DemandDataStore store, ShopGuiPlusBridge shopGui) {
        this.plugin = plugin;
        this.store = store;
        this.shopGui = shopGui;
    }

    @Override
    public void run() {
        try {
            int historyHours = Math.max(2, plugin.getConfig().getInt("history-hours", 24));
            double sensitivity = plugin.getConfig().getDouble("sensitivity", 1.6);
            double maxChangePercent = plugin.getConfig().getDouble("max-change-percent", 12.0);
            double minMultiplier = plugin.getConfig().getDouble("min-multiplier", 0.5);
            double maxMultiplier = plugin.getConfig().getDouble("max-multiplier", 3.0);
            boolean debug = plugin.getConfig().getBoolean("debug", false);

            store.pruneOlderThanHours(historyHours);

            long currentHour = store.currentEpochHour();

            Map<String, NavigableMap<Long, DemandDataStore.HourBucket>> buckets = store.snapshotBuckets();
            Map<String, Double> updatedMultipliers = new HashMap<>();

            for (Map.Entry<String, NavigableMap<Long, DemandDataStore.HourBucket>> entry : buckets.entrySet()) {
                String itemId = entry.getKey();
                NavigableMap<Long, DemandDataStore.HourBucket> perHour = entry.getValue();

                DemandDataStore.HourBucket last = perHour.get(currentHour);
                if (last == null) {
                    continue;
                }

                double lastRatio = ratio(last.buys(), last.sells());
                double prevAvg = averageRatio(perHour, currentHour - (historyHours - 1), currentHour - 1);
                if (prevAvg <= 0) {
                    prevAvg = 1.0; // Neutral ratio baseline to allow immediate changes
                }

                double trend = (lastRatio / prevAvg) - 1.0; // positive => demand rising
                double desiredPercent = trend * sensitivity * 100.0;
                double cappedPercent = clamp(desiredPercent, -maxChangePercent, maxChangePercent);

                double currentMultiplier = store.getMultiplier(itemId);
                double nextMultiplier = currentMultiplier * (1.0 + cappedPercent / 100.0);
                nextMultiplier = clamp(nextMultiplier, minMultiplier, maxMultiplier);

                store.setMultiplier(itemId, nextMultiplier);
                updatedMultipliers.put(itemId, nextMultiplier);

                if (debug) {
                    plugin.getLogger().info(String.format(
                            "DemandBalancer debug: %s last(b=%d s=%d r=%.3f) prevAvg=%.3f trend=%+.3f mult %.3f -> %.3f",
                            itemId, last.buys(), last.sells(), lastRatio, prevAvg, trend, currentMultiplier, nextMultiplier));
                }
            }

            store.save();
            if (shopGui.isEnabled()) {
                shopGui.applyMultipliers(updatedMultipliers);
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "Hourly balancing task failed.", ex);
        }
    }

    private static double ratio(int buys, int sells) {
        return (buys + 1.0) / (sells + 1.0);
    }

    private static double averageRatio(NavigableMap<Long, DemandDataStore.HourBucket> perHour, long fromHour, long toHourInclusive) {
        if (toHourInclusive < fromHour) {
            return 0.0;
        }
        double sum = 0.0;
        int count = 0;
        for (Map.Entry<Long, DemandDataStore.HourBucket> e : perHour.subMap(fromHour, true, toHourInclusive, true).entrySet()) {
            DemandDataStore.HourBucket b = e.getValue();
            sum += ratio(b.buys(), b.sells());
            count++;
        }
        return count == 0 ? 0.0 : (sum / count);
    }

    private static double clamp(double value, double min, double max) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }
}

