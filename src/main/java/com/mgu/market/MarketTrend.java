package com.mgu.market;

public enum MarketTrend {
    UP("▲"),
    DOWN("▼"),
    STABLE("→");

    private final String symbol;

    MarketTrend(String symbol) {
        this.symbol = symbol;
    }

    public String getSymbol() {
        return symbol;
    }

    public static MarketTrend fromPercent(double percent) {
        if (percent > 0.1D) {
            return UP;
        }
        if (percent < -0.1D) {
            return DOWN;
        }
        return STABLE;
    }
}
