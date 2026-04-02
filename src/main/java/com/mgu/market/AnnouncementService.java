package com.mgu.market;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;

public final class AnnouncementService {

    private final String prefix;
    private final double threshold;

    public AnnouncementService(String prefix, double threshold) {
        this.prefix = prefix == null ? "&b[Bazaar]" : prefix;
        this.threshold = Math.max(0.1, threshold);
    }

    public void announceIfSignificant(MarketItem item, double changePercent) {
        if (Math.abs(changePercent) < threshold) {
            return;
        }
        String tone = changePercent > 0 ? "increased" : "decreased";
        ChatColor color = changePercent > 0 ? ChatColor.GREEN : ChatColor.RED;
        String message = ChatColor.translateAlternateColorCodes('&', prefix)
                + ChatColor.GRAY + " " + item.getDisplayName() + " price "
                + color + tone + ChatColor.WHITE + String.format(" %+.1f%%", changePercent)
                + ChatColor.GRAY + " due to " + (changePercent > 0 ? "high demand" : "oversupply");
        Bukkit.getServer().broadcastMessage(message);
    }
}
