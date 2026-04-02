package com.mgu.market.commands;

import com.mgu.market.MarketManager;
import com.mgu.market.MarketPlugin;
import com.mgu.market.integration.ShopGuiBridge;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class SimulateCommand extends SubCommand {

    public SimulateCommand(MarketPlugin plugin, MarketManager manager) {
        super(plugin, manager, "simulate", "market.bazaar.admin", "bazaar simulate <item> <buy|sell> <amount>",
                "Inject fake demand for testing", "fake");
    }

    @Override
    public void execute(CommandSender sender, String label, String[] args) {
        if (args.length < 4) {
            sender.sendMessage(ChatColor.RED + "Usage: /bazaar simulate <item> <buy|sell> <amount>");
            return;
        }
        String itemId = args[1];
        String action = args[2].toLowerCase(Locale.ROOT);
        int amount;
        try {
            amount = Integer.parseInt(args[3]);
        } catch (NumberFormatException ex) {
            sender.sendMessage(ChatColor.RED + "Invalid amount: " + args[3]);
            return;
        }
        if (amount <= 0) {
            sender.sendMessage(ChatColor.RED + "Amount must be positive.");
            return;
        }
        UUID actor = (sender instanceof Player player) ? player.getUniqueId() : null;
        if (action.equals("buy")) {
            manager.recordBuy(actor, itemId, amount);
            refreshShopGui();
            sender.sendMessage(ChatColor.GREEN + "Simulated buy of " + amount + " " + itemId + " units.");
            return;
        }
        if (action.equals("sell")) {
            manager.recordSell(actor, itemId, amount);
            refreshShopGui();
            sender.sendMessage(ChatColor.GREEN + "Simulated sell of " + amount + " " + itemId + " units.");
            return;
        }
        sender.sendMessage(ChatColor.RED + "Unknown action '" + action + "'. Use buy or sell.");
    }

    private void refreshShopGui() {
        ShopGuiBridge bridge = plugin.getShopGuiBridge();
        if (bridge != null) {
            bridge.applyBazaarPrices();
        }
    }
}
