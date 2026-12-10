package dev.zm.visibility.manager;

import dev.zm.visibility.zMVisibility;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class RegionTracker {
    private final zMVisibility plugin;
    private final Map<UUID, BlockPosition> lastPositions = new HashMap<>();

    public RegionTracker(zMVisibility plugin) {
        this.plugin = plugin;
    }

    public void evaluate(Player player, Location location, boolean force) {
        if (location == null || location.getWorld() == null) {
            return;
        }
        UUID playerId = player.getUniqueId();
        UUID worldId = location.getWorld().getUID();
        int blockX = location.getBlockX();
        int blockY = location.getBlockY();
        int blockZ = location.getBlockZ();
        if (!force) {
            BlockPosition previous = lastPositions.get(playerId);
            if (previous != null && previous.worldId().equals(worldId)
                    && previous.x() == blockX && previous.y() == blockY && previous.z() == blockZ) {
                return;
            }
        }

        lastPositions.put(playerId, new BlockPosition(worldId, blockX, blockY, blockZ));
        Set<String> matching = plugin.getRegionService().matchingRegions(location);
        Set<String> effective = plugin.getBypassManager().effectiveRegions(player, matching);
        plugin.getVisibilityManager().apply(player, effective);
    }

    public void reevaluateOnlinePlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            plugin.getBypassManager().load(player);
            plugin.getVisibilityManager().registerViewer(player);
            evaluate(player, player.getLocation(), true);
        }
    }

    public void clear(UUID playerId) {
        lastPositions.remove(playerId);
    }

    public void clear() {
        lastPositions.clear();
    }

    private record BlockPosition(UUID worldId, int x, int y, int z) {
    }
}
