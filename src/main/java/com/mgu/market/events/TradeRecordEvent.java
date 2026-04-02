package com.mgu.market.events;

import java.util.UUID;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

public final class TradeRecordEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID player;
    private final String itemId;
    private final int requestedAmount;
    private final int recordedAmount;
    private final TradeType type;

    public TradeRecordEvent(UUID player, String itemId, int requestedAmount, int recordedAmount, TradeType type) {
        this.player = player;
        this.itemId = itemId;
        this.requestedAmount = requestedAmount;
        this.recordedAmount = recordedAmount;
        this.type = type;
    }

    public UUID getPlayer() {
        return player;
    }

    public String getItemId() {
        return itemId;
    }

    public int getRequestedAmount() {
        return requestedAmount;
    }

    public int getRecordedAmount() {
        return recordedAmount;
    }

    public TradeType getType() {
        return type;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
