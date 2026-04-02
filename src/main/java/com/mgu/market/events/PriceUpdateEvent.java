package com.mgu.market.events;

import com.mgu.market.MarketItem;
import com.mgu.market.MarketStats;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

public final class PriceUpdateEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final MarketItem item;
    private final double oldPrice;
    private final double newPrice;
    private final double changePercent;
    private final MarketStats.MarketStatsSnapshot stats;
    private final double demandValue;
    private final double totalVolume;

    public PriceUpdateEvent(MarketItem item, double oldPrice, double newPrice, double changePercent,
            MarketStats.MarketStatsSnapshot stats, double demandValue, double totalVolume) {
        this.item = item;
        this.oldPrice = oldPrice;
        this.newPrice = newPrice;
        this.changePercent = changePercent;
        this.stats = stats;
        this.demandValue = demandValue;
        this.totalVolume = totalVolume;
    }

    public MarketItem getItem() {
        return item;
    }

    public double getOldPrice() {
        return oldPrice;
    }

    public double getNewPrice() {
        return newPrice;
    }

    public double getChangePercent() {
        return changePercent;
    }

    public MarketStats.MarketStatsSnapshot getStats() {
        return stats;
    }

    public double getDemandValue() {
        return demandValue;
    }

    public double getTotalVolume() {
        return totalVolume;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
