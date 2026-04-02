package com.mgu.market.commands;

import com.mgu.market.MarketItem;
import com.mgu.market.MarketManager;
import com.mgu.market.MarketPlugin;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

public final class TopCommand extends SubCommand {

    public TopCommand(MarketPlugin plugin, MarketManager manager) {
        super(plugin, manager, "top", "market.bazaar.use", "bazaar top", "Show the most volatile items");
    }

    @Override
    public void execute(CommandSender sender, String label, String[] args) {
        List<MarketItem> items = new ArrayList<>(manager.getItems());
        if (items.isEmpty()) {
            sender.sendMessage(ChatColor.YELLOW + "No bazaar items available yet.");
            return;
        }
        items.sort(Comparator.comparingDouble(MarketItem::getLastChangePercent).reversed());
        sender.sendMessage(ChatColor.AQUA + "Top rising items:");
        for (int i = 0; i < Math.min(5, items.size()); i++) {
            MarketItem item = items.get(i);
            sender.sendMessage(formatLine(item));
        }
        sender.sendMessage(ChatColor.AQUA + "Top falling items:");
        items.sort(Comparator.comparingDouble(MarketItem::getLastChangePercent));
        for (int i = 0; i < Math.min(5, items.size()); i++) {
            MarketItem item = items.get(i);
            sender.sendMessage(formatLine(item));
        }
    }

    private String formatLine(MarketItem item) {
        return ChatColor.GRAY + item.getDisplayName() + ChatColor.WHITE + " » "
                + (item.getLastChangePercent() >= 0 ? ChatColor.GREEN : ChatColor.RED)
                + String.format("%+.2f%%", item.getLastChangePercent());
    }
}
