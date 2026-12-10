package dev.zm.visibility.command;

import dev.zm.visibility.config.PluginConfig;
import dev.zm.visibility.manager.BypassManager;
import dev.zm.visibility.manager.VisibilityManager;
import dev.zm.visibility.util.Messages;
import dev.zm.visibility.zMVisibility;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class VisibilityCommand implements CommandExecutor, TabCompleter {
    private static final String ADMIN_PERMISSION = "zmvisibility.admin";
    private static final List<String> SUBCOMMANDS = List.of("reload", "see", "list", "help");
    private static final List<String> TOGGLE_OPTIONS = List.of("true", "false");

    private final zMVisibility plugin;
    private final BypassManager bypassManager;
    private final VisibilityManager visibilityManager;
    private final Messages messages;

    public VisibilityCommand(zMVisibility plugin, BypassManager bypassManager,
                             VisibilityManager visibilityManager, Messages messages) {
        this.plugin = plugin;
        this.bypassManager = bypassManager;
        this.visibilityManager = visibilityManager;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendHelp(sender, label);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> {
                if (!requireAdmin(sender)) {
                    return true;
                }
                plugin.reloadPlugin();
                messages.send(sender, "admin-reloaded", Map.of(
                        "regions", Integer.toString(plugin.getPluginConfig().regions().size())));
            }
            case "see" -> handleSee(sender, args);
            case "list" -> {
                if (requireAdmin(sender)) {
                    sendList(sender);
                }
            }
            case "help" -> sendHelp(sender, label);
            default -> messages.send(sender, "admin-unknown-subcommand", Map.of("label", label));
        }
        return true;
    }

    private void handleSee(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.sendPlayersOnly(sender);
            return;
        }
        if (!bypassManager.hasAnyBypass(player, plugin.getPluginConfig())) {
            messages.sendNoBypass(sender);
            return;
        }
        if (args.length == 1) {
            messages.sendToggleState(sender, bypassManager.isToggleOn(player.getUniqueId()));
            return;
        }
        if (args.length != 2 || (!args[1].equalsIgnoreCase("true")
                && !args[1].equalsIgnoreCase("false"))) {
            messages.send(sender, "usage-toggle");
            return;
        }

        boolean enabled = Boolean.parseBoolean(args[1]);
        visibilityManager.setViewerToggle(player, enabled);
        messages.sendToggleResult(sender, enabled);
    }

    private boolean requireAdmin(CommandSender sender) {
        if (sender.hasPermission(ADMIN_PERMISSION)) {
            return true;
        }
        messages.send(sender, "admin-no-permission");
        return false;
    }

    private void sendList(CommandSender sender) {
        List<PluginConfig.RegionRef> regions = plugin.getPluginConfig().regions();
        if (regions.isEmpty()) {
            messages.send(sender, "admin-empty-regions");
            return;
        }
        messages.send(sender, "admin-region-count", Map.of("count", Integer.toString(regions.size())));
        for (PluginConfig.RegionRef region : regions) {
            messages.send(sender, "admin-region-entry", Map.of("region", region.toString()));
        }
    }

    private void sendHelp(CommandSender sender, String label) {
        Map<String, String> placeholders = Map.of("label", label);
        messages.send(sender, "admin-help-title");
        messages.send(sender, "admin-help-see", placeholders);
        if (sender.hasPermission(ADMIN_PERMISSION)) {
            messages.send(sender, "admin-help-reload", placeholders);
            messages.send(sender, "admin-help-list", placeholders);
            messages.send(sender, "admin-help-help", placeholders);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> matches = new ArrayList<>();
            for (String subcommand : SUBCOMMANDS) {
                if (subcommand.equals("see") || subcommand.equals("help")
                        || sender.hasPermission(ADMIN_PERMISSION)) {
                    if (subcommand.startsWith(prefix)) {
                        matches.add(subcommand);
                    }
                }
            }
            return matches;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("see")
                && sender instanceof Player player
                && bypassManager.hasAnyBypass(player, plugin.getPluginConfig())) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return TOGGLE_OPTIONS.stream().filter(option -> option.startsWith(prefix)).toList();
        }
        return List.of();
    }
}
