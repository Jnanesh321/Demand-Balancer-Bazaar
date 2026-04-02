package com.mgu.market;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class MarketStats {

    private static final UUID GLOBAL_PLAYER = new UUID(0L, 0L);

    private int totalBought;
    private int totalSold;
    private final Map<UUID, Integer> playerBuyMap = new HashMap<>();
    private final Map<UUID, Integer> playerSellMap = new HashMap<>();

    public synchronized int recordBuy(UUID player, int amount, int cap) {
        return record(player, amount, cap, true);
    }

    public synchronized int recordSell(UUID player, int amount, int cap) {
        return record(player, amount, cap, false);
    }

    private int record(UUID player, int amount, int cap, boolean buy) {
        if (amount <= 0 || cap <= 0) {
            return 0;
        }
        UUID key = normalize(player);
        Map<UUID, Integer> map = buy ? playerBuyMap : playerSellMap;
        int current = map.getOrDefault(key, 0);
        int allowed = Math.max(0, cap - current);
        int applied = Math.min(allowed, amount);
        if (applied > 0) {
            map.put(key, current + applied);
            if (buy) {
                totalBought += applied;
            } else {
                totalSold += applied;
            }
        }
        return applied;
    }

    public synchronized void reset() {
        totalBought = 0;
        totalSold = 0;
        playerBuyMap.clear();
        playerSellMap.clear();
    }

    public synchronized MarketStatsSnapshot snapshot() {
        return new MarketStatsSnapshot(totalBought, totalSold, playerBuyMap.size(), playerSellMap.size());
    }

    public synchronized boolean hasActivity() {
        return totalBought > 0 || totalSold > 0;
    }

    private static UUID normalize(UUID player) {
        if (player == null) {
            return GLOBAL_PLAYER;
        }
        return player;
    }

    public record MarketStatsSnapshot(int totalBought, int totalSold, int uniqueBuyers, int uniqueSellers) {
    }
}