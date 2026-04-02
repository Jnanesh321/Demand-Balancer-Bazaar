package com.mgu.market.commands;

import com.mgu.market.MarketManager;
import com.mgu.market.MarketPlugin;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

public final class DebugCommand extends SubCommand {

    public DebugCommand(MarketPlugin plugin, MarketManager manager) {
        super(plugin, manager, "debug", "market.bazaar.debug", "bazaar debug <on|off>",
                "Toggle debugging output for the bazaar");
    }

    @Override
    public void execute(CommandSender sender, String label, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(ChatColor.RED + "Usage: /bazaar debug <on|off>");
            return;
        }
        String token = args[1].toLowerCase();
        if ("on".equals(token)) {
            manager.setDebugMode(true);
            sender.sendMessage(ChatColor.GREEN + "Bazaar debug mode enabled.");
            return;
        }
        if ("off".equals(token)) {
            manager.setDebugMode(false);
            sender.sendMessage(ChatColor.YELLOW + "Bazaar debug mode disabled.");
            return;
        }
        sender.sendMessage(ChatColor.RED + "Usage: /bazaar debug <on|off>");
    }
}
