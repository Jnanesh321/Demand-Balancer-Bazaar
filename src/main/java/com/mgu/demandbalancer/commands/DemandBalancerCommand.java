package com.mgu.demandbalancer.commands;

import com.mgu.demandbalancer.DemandDataStore;
import com.mgu.demandbalancer.DemandBalancerPlugin;
import com.mgu.demandbalancer.shopgui.ShopGuiPlusBridge;
import com.mgu.demandbalancer.HourlyBalancerTask;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

public final class DemandBalancerCommand implements CommandExecutor, TabCompleter {

    private final DemandBalancerPlugin plugin;
    private final DemandDataStore store;
    private final ShopGuiPlusBridge bridge;
    private final HourlyBalancerTask task;

    public DemandBalancerCommand(DemandBalancerPlugin plugin, DemandDataStore store, ShopGuiPlusBridge bridge, HourlyBalancerTask task) {
        this.plugin = plugin;
        this.store = store;
        this.bridge = bridge;
        this.task = task;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendUsage(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "info" -> {
                if (!sender.hasPermission("demandbalancer.mod")) {
                    sender.sendMessage("You do not have permission.");
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage("Usage: /" + label + " info <item>");
                    return true;
                }
                showInfo(sender, args[1]);
                return true;
            }
            case "list" -> {
                if (!sender.hasPermission("demandbalancer.mod")) {
                    sender.sendMessage("You do not have permission.");
                    return true;
                }
                int limit = 10;
                if (args.length >= 2) {
                    try {
                        limit = Integer.parseInt(args[1]);
                    } catch (NumberFormatException ignored) {
                        limit = 10;
                    }
                }
                limit = Math.max(1, Math.min(50, limit));
                showTopMultipliers(sender, limit);
                return true;
            }
            case "forceupdate" -> {
                if (!sender.hasPermission("demandbalancer.admin")) {
                    sender.sendMessage("You do not have permission.");
                    return true;
                }
                plugin.getLogger().info(sender.getName() + " ran /demandbalancer forceupdate");
                if (task != null) {
                    task.run();
                }
                sender.sendMessage("DemandBalancer: ran balancing once.");
                return true;
            }
            case "reload" -> {
                if (!sender.hasPermission("demandbalancer.admin")) {
                    sender.sendMessage("You do not have permission.");
                    return true;
                }
                plugin.getLogger().info(sender.getName() + " ran /demandbalancer reload");
                plugin.reloadPlugin();
                sender.sendMessage("DemandBalancer: reloaded config + demand data.");
                return true;
            }
            case "debug" -> {
                if (!sender.hasPermission("demandbalancer.admin")) {
                    sender.sendMessage("You do not have permission.");
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage("Usage: /" + label + " debug <on|off>");
                    return true;
                }
                boolean enabled = parseBoolean(args[1]);
                plugin.getLogger().info(sender.getName() + " ran /demandbalancer debug " + enabled);
                plugin.getConfig().set("debug", enabled);
                plugin.savePlugin();
                sender.sendMessage("DemandBalancer debug=" + enabled);
                return true;
            }
            default -> {
                sendUsage(sender);
                return true;
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> options = new ArrayList<>();
            if (sender.hasPermission("demandbalancer.mod")) {
                options.add("info");
                options.add("list");
            }
            
            if (sender.hasPermission("demandbalancer.admin")) {
                options.add("forceupdate");
                options.add("reload");
                options.add("debug");
            }
            
            return options.stream()
                    .filter(s -> s.startsWith(prefix)).collect(Collectors.toList());
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("info") && sender.hasPermission("demandbalancer.mod")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            if (store == null) return List.of();
            return store.snapshotMultipliers().keySet().stream()
                    .filter(s -> s.startsWith(prefix)).limit(30).collect(Collectors.toList());
        }
        return List.of();
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage("Usage: /demandbalancer <info|list|forceupdate|reload|debug>");
        sender.sendMessage("Example: /demandbalancer info diamond");
    }

    private void showInfo(CommandSender sender, String rawItemId) {
        if (store == null) {
            sender.sendMessage("DemandDataStore not initialized yet.");
            return;
        }

        String itemId = DemandDataStore.normalize(rawItemId);
        long currentHour = store.currentEpochHour();
        double multiplier = store.getMultiplier(itemId);

        Double baseBuy = bridge == null ? null : bridge.getBaseBuyPrice(itemId);

        sender.sendMessage("Item: " + itemId + (itemId.equals(rawItemId.toLowerCase(Locale.ROOT)) ? "" : " (normalized from " + rawItemId + ")"));
        sender.sendMessage(String.format(Locale.ROOT, "Multiplier: %.4f", multiplier));
        if (baseBuy != null) {
            double finalBuy = baseBuy * multiplier;
            double sellFactor = plugin.getConfig().getDouble("sell-price-factor", 0.80);
            sender.sendMessage(String.format(Locale.ROOT, "BaseBuy: %.2f FinalBuy: %.2f FinalSell: %.2f",
                    baseBuy, finalBuy, finalBuy * sellFactor));
        } else {
            sender.sendMessage("No ShopGUI+ base price found for this item ID.");
        }
        
        DemandDataStore.HourBucket currentBucket = store.getBucket(itemId, currentHour);
        if (currentBucket != null) {
            sender.sendMessage(String.format(Locale.ROOT, "Current Hour (%d): buys=%d sells=%d",
                    currentHour, currentBucket.buys(), currentBucket.sells()));
        } else {
            sender.sendMessage("Current Hour: no recorded transactions yet.");
        }
    }

    private void showTopMultipliers(CommandSender sender, int limit) {
        if (store == null) {
            sender.sendMessage("DemandDataStore not initialized yet.");
            return;
        }

        Map<String, Double> multipliers = store.snapshotMultipliers();
        if (multipliers.isEmpty()) {
            sender.sendMessage("No multipliers stored yet. Wait for the first balancing run.");
            return;
        }

        List<Map.Entry<String, Double>> top = new ArrayList<>(multipliers.entrySet());
        top.sort(Comparator.comparingDouble(Map.Entry<String, Double>::getValue).reversed());
        List<Map.Entry<String, Double>> sliced = top.stream().limit(limit).toList();

        sender.sendMessage("Top multipliers (limit=" + limit + "):");
        for (Map.Entry<String, Double> e : sliced) {
            sender.sendMessage(" - " + e.getKey() + ": " + String.format(Locale.ROOT, "%.4f", e.getValue()));
        }
    }

    private static boolean parseBoolean(String value) {
        String v = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return v.equals("true") || v.equals("on") || v.equals("1") || v.equals("yes");
    }
}
