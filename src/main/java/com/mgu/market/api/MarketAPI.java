package com.mgu.market.api;

import java.util.UUID;

public interface MarketAPI {

    double getPrice(String itemId);

    boolean hasItem(String itemId);

    void setPrice(String itemId, double value);

    void recordBuy(UUID player, String itemId, int amount);

    void recordSell(UUID player, String itemId, int amount);
}