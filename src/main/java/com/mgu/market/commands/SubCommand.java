package com.mgu.market.commands;

import com.mgu.market.MarketManager;
import com.mgu.market.MarketPlugin;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.bukkit.command.CommandSender;

public abstract class SubCommand {

    private final String name;
    private final List<String> aliases;
    private final String permission;
    private final String usage;
    private final String description;
    protected final MarketManager manager;
    protected final MarketPlugin plugin;

    protected SubCommand(MarketPlugin plugin, MarketManager manager, String name, String permission, String usage,
            String description, String... aliases) {
        this.plugin = plugin;
        this.manager = manager;
        this.name = name.toLowerCase(Locale.ROOT);
        this.permission = permission;
        this.usage = usage;
        this.description = description;
        List<String> resolved = new ArrayList<>();
        resolved.add(this.name);
        for (String alias : aliases) {
            resolved.add(alias.toLowerCase(Locale.ROOT));
        }
        this.aliases = Collections.unmodifiableList(resolved);
    }

    public String getName() {
        return name;
    }

    public List<String> getAliases() {
        return aliases;
    }

    public String getPermission() {
        return permission;
    }

    public String getUsage() {
        return usage;
    }

    public String getDescription() {
        return description;
    }

    public boolean canUse(CommandSender sender) {
        return permission == null || sender.hasPermission(permission);
    }

    public abstract void execute(CommandSender sender, String label, String[] args);

    public List<String> tabComplete(CommandSender sender, String[] args) {
        return Collections.emptyList();
    }
}
