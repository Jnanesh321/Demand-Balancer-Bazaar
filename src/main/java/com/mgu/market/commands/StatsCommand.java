package com.mgu.market.commands;

import com.mgu.market.MarketManager;
import com.mgu.market.MarketPlugin;
import com.mgu.market.MarketStats;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

public final class StatsCommand extends SubCommand {

    public StatsCommand(MarketPlugin plugin, MarketManager manager) {
        super(plugin, manager, "stats", "market.bazaar.admin", "bazaar stats <item>",
                "Show internal demand stats for an item");
    }

    @Override
    public void execute(CommandSender sender, String label, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(ChatColor.RED + "Usage: /bazaar stats <item>");
            return;
        }
        String itemId = args[1];
        MarketStats.MarketStatsSnapshot stats = manager.snapshotStats(itemId);
        sender.sendMessage(ChatColor.AQUA + "Bazaar stats for " + itemId + ":");
        sender.sendMessage(ChatColor.GRAY + "Total bought: " + ChatColor.GREEN + stats.totalBought());
        sender.sendMessage(ChatColor.GRAY + "Total sold: " + ChatColor.RED + stats.totalSold());
        sender.sendMessage(ChatColor.GRAY + "Unique buyers: " + ChatColor.YELLOW + stats.uniqueBuyers());
        sender.sendMessage(ChatColor.GRAY + "Unique sellers: " + ChatColor.YELLOW + stats.uniqueSellers());
    }
}
