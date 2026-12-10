package dev.zm.visibility;

import com.github.retrooper.packetevents.PacketEvents;
import dev.zm.visibility.command.VisibilityCommand;
import dev.zm.visibility.config.PluginConfig;
import dev.zm.visibility.integration.RegionProvider;
import dev.zm.visibility.integration.UnlimitedNametagsHook;
import dev.zm.visibility.integration.WorldGuardRegionProvider;
import dev.zm.visibility.listener.PacketVisibilityListener;
import dev.zm.visibility.listener.PlayerListener;
import dev.zm.visibility.manager.BypassManager;
import dev.zm.visibility.manager.RegionService;
import dev.zm.visibility.manager.RegionTracker;
import dev.zm.visibility.manager.VisibilityManager;
import dev.zm.visibility.util.ColorUtil;
import dev.zm.visibility.util.Messages;
import dev.zm.visibility.util.VersionChecker;
import net.kyori.adventure.text.Component;
import org.bstats.bukkit.Metrics;
import org.bukkit.Bukkit;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.plugin.java.JavaPlugin;

public final class zMVisibility extends JavaPlugin {

    private static final String SEPARATOR =
            "<dark_gray>──────────────────────────────────────────";

    private PluginConfig pluginConfig;
    private Messages messages;
    private BypassManager bypassManager;
    private VisibilityManager visibilityManager;
    private RegionService regionService;
    private RegionTracker regionTracker;
    private PacketVisibilityListener packetListener;
    private VersionChecker versionChecker;
    private BukkitTask permissionRefreshTask;

    @Override
    public void onEnable() {
        long startTime = System.currentTimeMillis();

        try {
            pluginConfig = new PluginConfig(this);
            pluginConfig.load();
            new Metrics(this, 35971);
            messages = new Messages(this, pluginConfig);
            bypassManager = new BypassManager(this);
            UnlimitedNametagsHook nametagsHook = new UnlimitedNametagsHook(this);
            visibilityManager = new VisibilityManager(this, bypassManager, messages, nametagsHook);
            nametagsHook.registerVisibilityListener(visibilityManager);
            regionService = new RegionService(pluginConfig, createRegionProvider());
            regionTracker = new RegionTracker(this);

            packetListener = new PacketVisibilityListener(visibilityManager);
            PacketEvents.getAPI().getEventManager().registerListener(packetListener);

            getServer().getPluginManager().registerEvents(
                    new PlayerListener(bypassManager, visibilityManager, regionTracker), this);

            registerCommands();
            regionTracker.reevaluateOnlinePlayers();

            permissionRefreshTask = getServer().getScheduler().runTaskTimer(
                    this, visibilityManager::refreshPermissionChanges, 20L, 20L);
            versionChecker = new VersionChecker(this, messages);
            getServer().getPluginManager().registerEvents(versionChecker, this);
            versionChecker.checkForUpdates();
        } catch (Throwable t) {
            getLogger().severe("Critical error during zMVisibility startup. Disabling plugin...");
            t.printStackTrace();
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        printStartupComplete(System.currentTimeMillis() - startTime);
    }

    @Override
    public void onDisable() {
        if (permissionRefreshTask != null) {
            permissionRefreshTask.cancel();
            permissionRefreshTask = null;
        }
        if (visibilityManager != null) {
            visibilityManager.cleanup();
        }
        if (regionTracker != null) {
            regionTracker.clear();
        }
        if (packetListener != null && PacketEvents.getAPI() != null) {
            PacketEvents.getAPI().getEventManager().unregisterListener(packetListener);
            packetListener = null;
        }
        versionChecker = null;

        printShutdownComplete();
    }

    public void reloadPlugin() {
        pluginConfig.load();
        messages.reload();
        if (regionService != null) {
            regionService = new RegionService(pluginConfig, createRegionProvider());
        }
        regionTracker.reevaluateOnlinePlayers();
    }

    private void printStartupComplete(long ms) {
        ConsoleCommandSender console = Bukkit.getConsoleSender();

        String version = getDescription().getVersion();
        String author = getDescription().getAuthors().isEmpty()
                ? "zMarkitos_"
                : getDescription().getAuthors().get(0);

        int regionCount = pluginConfig != null ? pluginConfig.regions().size() : 0;
        String regions = regionCount > 0
                ? "<white>" + regionCount + " <gray>configured"
                : "<gray>None";

        boolean wgEnabled = Bukkit.getPluginManager().isPluginEnabled("WorldGuard");
        String wg = wgEnabled
                ? "<color:#2ECC71>Hooked"
                : "<color:#E74C3C>Not found";

        boolean peEnabled = Bukkit.getPluginManager().isPluginEnabled("PacketEvents");
        String pe = peEnabled
                ? "<color:#2ECC71>Hooked"
                : "<color:#E74C3C>Unavailable";

        String bypass = bypassManager != null
                ? "<color:#2ECC71>Ready"
                : "<color:#E74C3C>Unavailable";

        console.sendMessage(ColorUtil.colorize(SEPARATOR));
        console.sendMessage(ColorUtil.colorize(
                "<color:#1295FF>zMVisibility <gray>v" + version
                        + " <dark_gray>by <white>" + author));
        console.sendMessage(Component.empty());

        console.sendMessage(ColorUtil.colorize(
                "  <dark_gray>• <gray>Regions: " + regions));
        console.sendMessage(ColorUtil.colorize(
                "  <dark_gray>• <gray>WorldGuard: " + wg));
        console.sendMessage(ColorUtil.colorize(
                "  <dark_gray>• <gray>PacketEvents: " + pe));
        console.sendMessage(ColorUtil.colorize(
                "  <dark_gray>• <gray>Bypass manager: " + bypass));
        console.sendMessage(ColorUtil.colorize(
                "  <dark_gray>• <gray>Server: <white>" + Bukkit.getMinecraftVersion()));
        console.sendMessage(ColorUtil.colorize(
                "  <dark_gray>• <gray>Java: <white>"
                        + System.getProperty("java.version")));
        console.sendMessage(Component.empty());

        console.sendMessage(ColorUtil.colorize(
                "<color:#2ECC71>✓ <white>Plugin enabled successfully <gray>(" + ms + "ms)"));
        console.sendMessage(ColorUtil.colorize(SEPARATOR));
    }

    private void printShutdownComplete() {
        ConsoleCommandSender console = Bukkit.getConsoleSender();
        String version = getDescription().getVersion();

        console.sendMessage(ColorUtil.colorize(SEPARATOR));
        console.sendMessage(ColorUtil.colorize(
                "<color:#1295FF>zMVisibility <gray>v" + version
                        + " <dark_gray>is shutting down..."));
        console.sendMessage(ColorUtil.colorize(
                "<color:#E74C3C>✗ <white>Plugin disabled successfully"));
        console.sendMessage(ColorUtil.colorize(SEPARATOR));
    }

    public PluginConfig getPluginConfig() { return pluginConfig; }
    public BypassManager getBypassManager() { return bypassManager; }
    public VisibilityManager getVisibilityManager() { return visibilityManager; }
    public RegionService getRegionService() { return regionService; }

    private RegionProvider createRegionProvider() {
        if (!getServer().getPluginManager().isPluginEnabled("WorldGuard")) {
            if (!pluginConfig.regions().isEmpty()) {
                getLogger().warning(
                        "WorldGuard is not installed; configured regions will not be applied.");
            }
            return null;
        }
        return new WorldGuardRegionProvider();
    }

    private void registerCommands() {
        VisibilityCommand visibilityCommand = new VisibilityCommand(
                this, bypassManager, visibilityManager, messages);
        PluginCommand command = getCommand("zmvisibility");
        if (command == null) {
            throw new IllegalStateException(
                    "The zmvisibility command is missing from plugin.yml.");
        }
        command.setExecutor(visibilityCommand);
        command.setTabCompleter(visibilityCommand);
    }
}