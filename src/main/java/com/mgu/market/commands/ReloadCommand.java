package com.mgu.market.commands;

import com.mgu.market.MarketManager;
import com.mgu.market.MarketPlugin;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

public final class ReloadCommand extends SubCommand {

    public ReloadCommand(MarketPlugin plugin, MarketManager manager) {
        super(plugin, manager, "reload", "market.bazaar.admin", "bazaar reload",
                "Reload bazaar configuration and data");
    }

    @Override
    public void execute(CommandSender sender, String label, String[] args) {
        plugin.reloadConfig();
        manager.load();
        sender.sendMessage(ChatColor.GREEN + "Bazaar configuration reloaded.");
    }
}
