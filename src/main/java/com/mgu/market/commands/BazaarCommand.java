package com.mgu.market.commands;

import com.mgu.market.MarketManager;
import com.mgu.market.MarketPlugin;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

public final class BazaarCommand implements CommandExecutor, TabCompleter {

    private final MarketPlugin plugin;
    private final MarketManager manager;
    private final Map<String, SubCommand> subCommands = new LinkedHashMap<>();

    public BazaarCommand(MarketPlugin plugin, MarketManager manager) {
        this.plugin = plugin;
        this.manager = manager;
        register(new InfoCommand(plugin, manager));
        register(new TopCommand(plugin, manager));
        register(new TrendCommand(plugin, manager));
        register(new ForceUpdateCommand(plugin, manager));
        register(new SetPriceCommand(plugin, manager));
        register(new SimulateCommand(plugin, manager));
        register(new StatsCommand(plugin, manager));
        register(new ReloadCommand(plugin, manager));
        register(new DebugCommand(plugin, manager));
        register(new StressTestCommand(plugin, manager));
    }

    private void register(SubCommand command) {
        for (String alias : command.getAliases()) {
            subCommands.put(alias, command);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!sender.hasPermission("market.bazaar.use")) {
                sender.sendMessage(ChatColor.RED + "You need permission to view bazaar commands.");
                return true;
            }
            sender.sendMessage(ChatColor.BLUE + "Bazaar commands reroute pricing through ShopGUI+.");
            showHelp(sender);
            return true;
        }
        String key = args[0].toLowerCase(Locale.ROOT);
        if ("help".equals(key)) {
            showHelp(sender);
            return true;
        }
        SubCommand sub = subCommands.get(key);
        if (sub == null) {
            sender.sendMessage(ChatColor.RED + "Unknown bazaar sub-command. Use /bazaar help.");
            return true;
        }
        if (!sub.canUse(sender)) {
            sender.sendMessage(ChatColor.RED + "You lack permission to run this command.");
            return true;
        }
        sub.execute(sender, label, args);
        return true;
    }

    private void showHelp(CommandSender sender) {
        sender.sendMessage(ChatColor.BLUE + "Bazaar Subcommands:");
        subCommands.values().stream().distinct().forEach(sub -> {
            sender.sendMessage(ChatColor.GRAY + "/bazaar " + sub.getName() + " - " + sub.getDescription());
        });
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return subCommands.keySet().stream()
                    .filter(name -> name.startsWith(args[0].toLowerCase(Locale.ROOT)))
                    .sorted()
                    .collect(Collectors.toList());
        }
        SubCommand sub = subCommands.get(args[0].toLowerCase(Locale.ROOT));
        if (sub != null) {
            return sub.tabComplete(sender, args);
        }
        return List.of();
    }
}
