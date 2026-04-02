package com.mgu.market;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

public final class MarketItem {

    private final String id;
    private final String displayName;
    private final double minPrice;
    private final double maxPrice;
    private final int historyLimit;
    private final Deque<Double> priceHistory = new ArrayDeque<>();
    private double currentPrice;
    private double lastChangePercent;
    private MarketTrend trend = MarketTrend.STABLE;

    public MarketItem(String id, String displayName, double startPrice, double minPrice, double maxPrice, int historyLimit) {
        if (historyLimit <= 0) {
            throw new IllegalArgumentException("History limit must be positive.");
        }
        this.id = normalize(id);
        this.displayName = displayName == null || displayName.isBlank() ? formatDisplayName(this.id) : displayName;
        this.minPrice = Math.max(0.0, Math.min(minPrice, maxPrice));
        this.maxPrice = Math.max(this.minPrice, maxPrice);
        this.historyLimit = historyLimit;
        this.currentPrice = clamp(startPrice);
        pushHistory(this.currentPrice);
    }

    public synchronized void updatePrice(double newPrice, double changePercent) {
        this.currentPrice = clamp(newPrice);
        this.lastChangePercent = changePercent;
        this.trend = MarketTrend.fromPercent(changePercent);
        pushHistory(this.currentPrice);
    }

    public synchronized void loadHistory(List<Double> history) {
        priceHistory.clear();
        if (history == null) {
            pushHistory(currentPrice);
            return;
        }
        for (Double entry : history) {
            if (entry == null) {
                continue;
            }
            priceHistory.addLast(clamp(entry));
            if (priceHistory.size() > historyLimit) {
                priceHistory.removeFirst();
            }
        }
        if (priceHistory.isEmpty()) {
            pushHistory(currentPrice);
        }
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public synchronized double getCurrentPrice() {
        return currentPrice;
    }

    public double getMinPrice() {
        return minPrice;
    }

    public double getMaxPrice() {
        return maxPrice;
    }

    public synchronized double getLastChangePercent() {
        return lastChangePercent;
    }

    public synchronized MarketTrend getTrend() {
        return trend;
    }

    public synchronized List<Double> getPriceHistory() {
        return Collections.unmodifiableList(new ArrayList<>(priceHistory));
    }

    private void pushHistory(double price) {
        priceHistory.addLast(price);
        while (priceHistory.size() > historyLimit) {
            priceHistory.removeFirst();
        }
    }

    private double clamp(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            value = currentPrice;
        }
        return Math.max(minPrice, Math.min(maxPrice, value));
    }

    private static String normalize(String candidate) {
        if (candidate == null) {
            return "";
        }
        return candidate.trim().toLowerCase();
    }

    private static String formatDisplayName(String normalized) {
        if (normalized.isEmpty()) {
            return "Unknown Item";
        }
        String[] parts = normalized.split("[-_. ]");
        StringBuilder builder = new StringBuilder();
        for (String part : parts) {
            if (part.isBlank()) {
                continue;
            }
            builder.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1)).append(' ');
        }
        return builder.toString().trim();
    }
}