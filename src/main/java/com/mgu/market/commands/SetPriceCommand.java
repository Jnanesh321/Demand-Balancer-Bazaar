package com.mgu.market.commands;

import com.mgu.market.MarketManager;
import com.mgu.market.MarketPlugin;
import com.mgu.market.integration.ShopGuiBridge;
import java.text.DecimalFormat;
import java.util.Locale;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

public final class SetPriceCommand extends SubCommand {

    private static final DecimalFormat PRICE_FORMAT = new DecimalFormat("#,##0.00");

    public SetPriceCommand(MarketPlugin plugin, MarketManager manager) {
        super(plugin, manager, "setprice", "market.bazaar.admin", "bazaar setprice <item> <price>",
                "Force a price for an item");
    }

    @Override
    public void execute(CommandSender sender, String label, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(ChatColor.RED + "Usage: /bazaar setprice <item> <price>");
            return;
        }
        String itemId = args[1];
        double price;
        try {
            price = Double.parseDouble(args[2]);
        } catch (NumberFormatException ex) {
            sender.sendMessage(ChatColor.RED + "Invalid price: " + args[2]);
            return;
        }
        manager.setPrice(itemId, price);
        ShopGuiBridge bridge = plugin.getShopGuiBridge();
        if (bridge != null) {
            bridge.applyBazaarPrices();
        }
        sender.sendMessage(ChatColor.GREEN + "Price for " + itemId + " set to $" + PRICE_FORMAT.format(price) + ".");
    }
}
