package com.mgu.market.commands;

import com.mgu.market.MarketManager;
import com.mgu.market.MarketPlugin;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

public final class StressTestCommand extends SubCommand {

    public StressTestCommand(MarketPlugin plugin, MarketManager manager) {
        super(plugin, manager, "stresstest", "market.bazaar.admin", "bazaar stresstest <item> <iterations>",
                "Simulate many trades for load testing", "test");
    }

    @Override
    public void execute(CommandSender sender, String label, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(ChatColor.RED + "Usage: /bazaar stresstest <item> <iterations>");
            return;
        }
        String itemId = args[1];
        int iterations;
        try {
            iterations = Integer.parseInt(args[2]);
        } catch (NumberFormatException ex) {
            sender.sendMessage(ChatColor.RED + "Invalid iteration count: " + args[2]);
            return;
        }
        iterations = Math.min(Math.max(1, iterations), 1000);
        int totalBought = 0;
        int totalSold = 0;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < iterations; i++) {
            UUID fake = UUID.randomUUID();
            int amount = random.nextInt(5, 51);
            if (random.nextBoolean()) {
                manager.recordBuy(fake, itemId, amount);
                totalBought += amount;
            } else {
                manager.recordSell(fake, itemId, amount);
                totalSold += amount;
            }
        }
        sender.sendMessage(ChatColor.GREEN + "Stress test complete: " + totalBought + " buys, " + totalSold + " sells recorded.");
    }
}
