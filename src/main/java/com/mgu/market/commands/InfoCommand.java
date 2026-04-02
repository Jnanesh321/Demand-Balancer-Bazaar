package com.mgu.market.commands;

import com.mgu.market.MarketItem;
import com.mgu.market.MarketManager;
import com.mgu.market.MarketPlugin;
import java.text.DecimalFormat;
import java.util.Locale;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

public final class InfoCommand extends SubCommand {

    private static final DecimalFormat PRICE_FORMAT = new DecimalFormat("#,##0.00");

    public InfoCommand(MarketPlugin plugin, MarketManager manager) {
        super(plugin, manager, "info", "market.bazaar.use", "bazaar info <item>",
                "Show the current price and trend for an item", "i");
    }

    @Override
    public void execute(CommandSender sender, String label, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(ChatColor.RED + "Usage: /bazaar info <item>");
            return;
        }
        MarketItem item = manager.findItem(args[1]);
        if (item == null) {
            sender.sendMessage(ChatColor.RED + "No bazaar entry for '" + args[1] + "'.");
            return;
        }
        sender.sendMessage(ChatColor.AQUA + "Bazaar » " + ChatColor.WHITE + item.getDisplayName());
        sender.sendMessage(ChatColor.GRAY + "Price: " + ChatColor.GREEN + "$" + PRICE_FORMAT.format(item.getCurrentPrice()));
        double change = item.getLastChangePercent();
        ChatColor changeColor = change > 0 ? ChatColor.GREEN : change < 0 ? ChatColor.RED : ChatColor.YELLOW;
        sender.sendMessage(ChatColor.GRAY + "Last change: " + changeColor + String.format(Locale.ROOT, "%+.2f%%", change));
        sender.sendMessage(ChatColor.GRAY + "Trend: " + item.getTrend().getSymbol());
    }
}
