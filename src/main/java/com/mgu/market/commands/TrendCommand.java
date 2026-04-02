package com.mgu.market.commands;

import com.mgu.market.MarketItem;
import com.mgu.market.MarketManager;
import com.mgu.market.MarketPlugin;
import java.text.DecimalFormat;
import java.util.List;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

public final class TrendCommand extends SubCommand {

    private static final DecimalFormat PRICE_FORMAT = new DecimalFormat("#,##0.00");

    public TrendCommand(MarketPlugin plugin, MarketManager manager) {
        super(plugin, manager, "trend", "market.bazaar.use", "bazaar trend <item>",
                "Show recent price trend for an item", "history", "chart");
    }

    @Override
    public void execute(CommandSender sender, String label, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(ChatColor.RED + "Usage: /bazaar trend <item>");
            return;
        }
        MarketItem item = manager.findItem(args[1]);
        if (item == null) {
            sender.sendMessage(ChatColor.RED + "Item '" + args[1] + "' is not tracked.");
            return;
        }
        List<Double> history = item.getPriceHistory();
        if (history.size() < 2) {
            sender.sendMessage(ChatColor.YELLOW + "Not enough price history for " + item.getDisplayName() + ".");
            return;
        }
        sender.sendMessage(ChatColor.AQUA + "Trend for " + item.getDisplayName() + ":");
        int entries = Math.min(5, history.size() - 1);
        for (int i = history.size() - 1; i >= history.size() - entries; i--) {
            double current = history.get(i);
            double previous = history.get(i - 1);
            double percent = previous == 0 ? 0 : ((current - previous) / previous) * 100D;
            String change = percent >= 0 ? ChatColor.GREEN + String.format("+%.2f%%", percent)
                    : ChatColor.RED + String.format("%.2f%%", percent);
            sender.sendMessage(ChatColor.GRAY + "Cycle " + (history.size() - i) + ": $" + PRICE_FORMAT.format(current)
                    + ChatColor.WHITE + " (" + change + ChatColor.WHITE + ")");
        }
    }
}
