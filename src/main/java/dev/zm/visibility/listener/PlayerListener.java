package dev.zm.visibility.listener;

import dev.zm.visibility.manager.BypassManager;
import dev.zm.visibility.manager.RegionTracker;
import dev.zm.visibility.manager.VisibilityManager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class PlayerListener implements Listener {
    private final BypassManager bypassManager;
    private final VisibilityManager visibilityManager;
    private final RegionTracker regionTracker;

    public PlayerListener(BypassManager bypassManager, VisibilityManager visibilityManager,
                          RegionTracker regionTracker) {
        this.bypassManager = bypassManager;
        this.visibilityManager = visibilityManager;
        this.regionTracker = regionTracker;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        bypassManager.load(event.getPlayer());
        visibilityManager.registerViewer(event.getPlayer());
        regionTracker.evaluate(event.getPlayer(), event.getPlayer().getLocation(), true);
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (event.getTo() == null || event.getFrom().getWorld() != event.getTo().getWorld()) {
            return;
        }
        regionTracker.evaluate(event.getPlayer(), event.getTo(), false);
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        visibilityManager.updateViewerWorld(event.getPlayer());
        regionTracker.evaluate(event.getPlayer(), event.getPlayer().getLocation(), true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        visibilityManager.handleQuit(event.getPlayer());
        regionTracker.clear(event.getPlayer().getUniqueId());
    }
}
