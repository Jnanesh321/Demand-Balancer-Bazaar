package com.mgu.market.commands;

import com.mgu.market.MarketManager;
import com.mgu.market.MarketPlugin;
import com.mgu.market.integration.ShopGuiBridge;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

public final class ForceUpdateCommand extends SubCommand {

    public ForceUpdateCommand(MarketPlugin plugin, MarketManager manager) {
        super(plugin, manager, "forceupdate", "market.bazaar.admin", "bazaar forceupdate",
                "Force the bazaar to run a cycle immediately", "tick");
    }

    @Override
    public void execute(CommandSender sender, String label, String[] args) {
        manager.runCycle();
        ShopGuiBridge bridge = plugin.getShopGuiBridge();
        if (bridge != null) {
            bridge.applyBazaarPrices();
        }
        sender.sendMessage(ChatColor.GREEN + "Bazaar cycle executed manually.");
    }
}
