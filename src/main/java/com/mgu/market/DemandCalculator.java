package com.mgu.market;

public final class DemandCalculator {

    private final double sensitivity;
    private final double maxChangePercent;

    public DemandCalculator(double sensitivity, double maxChangePercent) {
        this.sensitivity = Math.max(0.01, sensitivity);
        this.maxChangePercent = Math.max(0.1, maxChangePercent);
    }

    public double calculateNewPrice(MarketItem item, MarketStats.MarketStatsSnapshot stats) {
        double oldPrice = Math.max(item.getMinPrice(), Math.max(0.01, item.getCurrentPrice()));
        if (stats == null) {
            return oldPrice;
        }
        int totalBought = stats.totalBought();
        int totalSold = stats.totalSold();
        if (totalBought + totalSold == 0) {
            return oldPrice;
        }
        double uniqueDemand = stats.uniqueBuyers() * 2.0 + totalBought;
        double uniqueSupply = stats.uniqueSellers() * 2.0 + totalSold;
        double demand = uniqueDemand - uniqueSupply;
        double totalVolume = Math.max(1, totalBought + totalSold);
        double changeFactor = demand / totalVolume;
        double priceChange = changeFactor * sensitivity;
        double smoothed = (oldPrice * 0.8) + ((oldPrice + priceChange) * 0.2);
        double rawPercent = ((smoothed - oldPrice) / oldPrice) * 100D;
        double cappedPercent = Math.max(-maxChangePercent, Math.min(maxChangePercent, rawPercent));
        double finalPrice = oldPrice * (1 + cappedPercent / 100D);
        return Math.max(item.getMinPrice(), Math.min(item.getMaxPrice(), finalPrice));
    }
}