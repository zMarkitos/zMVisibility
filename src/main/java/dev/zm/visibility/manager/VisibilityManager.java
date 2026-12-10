package dev.zm.visibility.manager;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import dev.zm.visibility.integration.UnlimitedNametagsHook;
import dev.zm.visibility.util.Messages;
import dev.zm.visibility.zMVisibility;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class VisibilityManager {
    private final zMVisibility plugin;
    private final BypassManager bypassManager;
    private final Messages messages;
    private final UnlimitedNametagsHook nametagsHook;
    private final Map<UUID, VisibilityState> hiddenPlayers = new ConcurrentHashMap<>();
    private final Map<UUID, ConcurrentHashMap<Integer, VisibilityState>> entitiesByWorld =
            new ConcurrentHashMap<>();
    private final Map<UUID, UUID> viewerWorlds = new ConcurrentHashMap<>();
    private final Map<UUID, Set<String>> viewerBypassPermissions = new ConcurrentHashMap<>();

    public VisibilityManager(zMVisibility plugin, BypassManager bypassManager, Messages messages,
                             UnlimitedNametagsHook nametagsHook) {
        this.plugin = plugin;
        this.bypassManager = bypassManager;
        this.messages = messages;
        this.nametagsHook = nametagsHook;
    }

    public boolean isHidden(UUID playerId) {
        return hiddenPlayers.containsKey(playerId);
    }

    public boolean hasHiddenPlayers() {
        return !hiddenPlayers.isEmpty();
    }

    public void apply(Player target, Set<String> activeRegions) {
        UUID playerId = target.getUniqueId();
        VisibilityState previous = hiddenPlayers.get(playerId);
        if (activeRegions.isEmpty()) {
            if (previous != null) {
                removeState(previous);
                if (previous.worldId().equals(target.getWorld().getUID())) {
                    refreshNonExemptViewers(target, previous);
                }
                messages.sendLeave(target);
                debug(target, "visible");
            }
            return;
        }

        UUID worldId = target.getWorld().getUID();
        Set<String> regions = activeRegions;
        if (previous != null && previous.worldId().equals(worldId)
                && previous.entityId() == target.getEntityId()
                && previous.activeRegions().equals(regions)) {
            return;
        }

        Set<UUID> exemptViewers = findExemptViewers(target, regions);
        VisibilityState current = new VisibilityState(playerId, worldId, target.getEntityId(),
                regions, exemptViewers);
        if (previous == null) {
            putState(current);
        } else if (previous.worldId().equals(worldId)
                && previous.entityId() == current.entityId()) {
            replaceState(previous, current);
        } else {
            removeState(previous);
            putState(current);
        }

        if (previous == null) {
            for (Player viewer : target.getWorld().getPlayers()) {
                if (!viewer.getUniqueId().equals(playerId)
                        && !current.exemptViewers().contains(viewer.getUniqueId())) {
                    hideViewer(viewer, target);
                }
            }
            messages.sendEnter(target);
            debug(target, "hidden");
            return;
        }

        if (!previous.worldId().equals(worldId)) {
            destroyForNonExemptViewers(target, current);
            return;
        }

        for (Player viewer : target.getWorld().getPlayers()) {
            UUID viewerId = viewer.getUniqueId();
            if (viewerId.equals(playerId)) {
                continue;
            }
            boolean wasExempt = previous.exemptViewers().contains(viewerId);
            boolean isExempt = current.exemptViewers().contains(viewerId);
            if (wasExempt && !isExempt) {
                hideViewer(viewer, target);
            } else if (!wasExempt && isExempt) {
                showViewer(viewer, target);
            }
        }
        debug(target, "updated");
    }

    public void registerViewer(Player viewer) {
        UUID viewerId = viewer.getUniqueId();
        viewerWorlds.put(viewerId, viewer.getWorld().getUID());
        viewerBypassPermissions.put(viewerId,
                bypassManager.bypassPermissions(viewer, activeRegionsInWorld(viewer.getWorld().getUID())));
        syncViewer(viewer, true);
    }

    public void updateViewerWorld(Player viewer) {
        UUID viewerId = viewer.getUniqueId();
        UUID newWorldId = viewer.getWorld().getUID();
        UUID oldWorldId = viewerWorlds.put(viewerId, newWorldId);
        if (oldWorldId != null && !oldWorldId.equals(newWorldId)) {
            removeViewerFromWorld(viewerId, oldWorldId);
        }
        viewerBypassPermissions.put(viewerId,
                bypassManager.bypassPermissions(viewer, activeRegionsInWorld(newWorldId)));
        syncViewer(viewer, true);
    }

    public void setViewerToggle(Player viewer, boolean enabled) {
        bypassManager.setToggle(viewer, enabled);
        syncViewer(viewer, false);
    }

    public void refreshPermissionChanges() {
        if (hiddenPlayers.isEmpty()) {
            return;
        }
        Map<UUID, Set<String>> activeRegionsByWorld = new HashMap<>();
        for (Map.Entry<UUID, ConcurrentHashMap<Integer, VisibilityState>> entry
                : entitiesByWorld.entrySet()) {
            Set<String> activeRegions = new HashSet<>();
            for (VisibilityState state : entry.getValue().values()) {
                activeRegions.addAll(state.activeRegions());
            }
            if (!activeRegions.isEmpty()) {
                activeRegionsByWorld.put(entry.getKey(), Set.copyOf(activeRegions));
            }
        }
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            UUID viewerId = viewer.getUniqueId();
            Set<String> currentPermissions =
                    bypassManager.bypassPermissions(viewer,
                            activeRegionsByWorld.getOrDefault(viewer.getWorld().getUID(), Set.of()));
            Set<String> previousPermissions = viewerBypassPermissions.put(viewerId, currentPermissions);
            if (previousPermissions != null && !previousPermissions.equals(currentPermissions)) {
                syncViewer(viewer, false);
            }
        }
    }

    private Set<String> activeRegionsInWorld(UUID worldId) {
        Map<Integer, VisibilityState> worldEntities = entitiesByWorld.get(worldId);
        if (worldEntities == null) {
            return Set.of();
        }
        Set<String> activeRegions = new HashSet<>();
        for (VisibilityState state : worldEntities.values()) {
            activeRegions.addAll(state.activeRegions());
        }
        return activeRegions.isEmpty() ? Set.of() : Set.copyOf(activeRegions);
    }

    public boolean shouldCancel(UUID viewerId, int entityId) {
        UUID worldId = viewerWorlds.get(viewerId);
        if (worldId == null) {
            return false;
        }
        Map<Integer, VisibilityState> worldEntities = entitiesByWorld.get(worldId);
        if (worldEntities == null) {
            return false;
        }
        VisibilityState state = worldEntities.get(entityId);
        return state != null && !state.playerId().equals(viewerId)
                && !state.exemptViewers().contains(viewerId);
    }

    public boolean shouldHideFrom(UUID viewerId, UUID targetId) {
        if (viewerId.equals(targetId)) {
            return false;
        }
        VisibilityState state = hiddenPlayers.get(targetId);
        return state != null && !state.exemptViewers().contains(viewerId);
    }

    public void handleQuit(Player player) {
        UUID playerId = player.getUniqueId();
        UUID worldId = viewerWorlds.remove(playerId);
        if (worldId != null) {
            removeViewerFromWorld(playerId, worldId);
        }
        viewerBypassPermissions.remove(playerId);
        VisibilityState state = hiddenPlayers.get(playerId);
        if (state != null) {
            removeState(state);
        }
        bypassManager.unload(playerId);
    }

    public void cleanup() {
        List<VisibilityState> states = new ArrayList<>(hiddenPlayers.values());
        hiddenPlayers.clear();
        entitiesByWorld.clear();
        viewerWorlds.clear();
        viewerBypassPermissions.clear();

        for (VisibilityState state : states) {
            Player target = Bukkit.getPlayer(state.playerId());
            if (target == null) {
                continue;
            }
            if (state.worldId().equals(target.getWorld().getUID())) {
                refreshNonExemptViewers(target, state);
            } else {
                refreshWorldViewers(target);
            }
        }
    }

    private Set<UUID> findExemptViewers(Player target, Set<String> regions) {
        Set<UUID> exempt = new HashSet<>();
        for (Player viewer : target.getWorld().getPlayers()) {
            if (!viewer.getUniqueId().equals(target.getUniqueId())
                    && bypassManager.isExempt(viewer, regions)) {
                exempt.add(viewer.getUniqueId());
            }
        }
        return Set.copyOf(exempt);
    }

    private void syncViewer(Player viewer, boolean forceResync) {
        UUID viewerId = viewer.getUniqueId();
        UUID worldId = viewer.getWorld().getUID();
        Map<Integer, VisibilityState> worldEntities = entitiesByWorld.get(worldId);
        if (worldEntities == null) {
            return;
        }

        for (VisibilityState state : worldEntities.values()) {
            if (state.playerId().equals(viewerId)) {
                continue;
            }
            boolean wasExempt = state.exemptViewers().contains(viewerId);
            boolean isExempt = bypassManager.isExempt(viewer, state.activeRegions());
            if (wasExempt != isExempt) {
                Set<UUID> updatedViewers = new HashSet<>(state.exemptViewers());
                if (isExempt) {
                    updatedViewers.add(viewerId);
                } else {
                    updatedViewers.remove(viewerId);
                }
                replaceState(state, new VisibilityState(state.playerId(), state.worldId(),
                        state.entityId(), state.activeRegions(), Set.copyOf(updatedViewers)));
            }
            if (isExempt && !wasExempt) {
                Player target = Bukkit.getPlayer(state.playerId());
                if (target != null && target.isOnline()) {
                    showViewer(viewer, target);
                }
            } else if (!isExempt && (wasExempt || forceResync)) {
                Player target = Bukkit.getPlayer(state.playerId());
                if (target != null && target.isOnline()) {
                    hideViewer(viewer, target);
                }
            }
        }
    }

    private void removeViewerFromWorld(UUID viewerId, UUID worldId) {
        Map<Integer, VisibilityState> worldEntities = entitiesByWorld.get(worldId);
        if (worldEntities == null) {
            return;
        }
        for (VisibilityState state : worldEntities.values()) {
            if (!state.exemptViewers().contains(viewerId)) {
                continue;
            }
            Set<UUID> updatedViewers = new HashSet<>(state.exemptViewers());
            updatedViewers.remove(viewerId);
            replaceState(state, new VisibilityState(state.playerId(), state.worldId(),
                    state.entityId(), state.activeRegions(), Set.copyOf(updatedViewers)));
        }
    }

    private void destroyForNonExemptViewers(Player target, VisibilityState state) {
        for (Player viewer : target.getWorld().getPlayers()) {
            if (!viewer.getUniqueId().equals(state.playerId())
                    && !state.exemptViewers().contains(viewer.getUniqueId())) {
                hideViewer(viewer, target);
            }
        }
    }

    private void refreshWorldViewers(Player target) {
        World world = target.getWorld();
        for (Player viewer : world.getPlayers()) {
            if (!viewer.getUniqueId().equals(target.getUniqueId())) {
                showViewer(viewer, target);
            }
        }
    }

    private void refreshNonExemptViewers(Player target, VisibilityState state) {
        for (Player viewer : target.getWorld().getPlayers()) {
            UUID viewerId = viewer.getUniqueId();
            if (!viewerId.equals(target.getUniqueId())
                    && !state.exemptViewers().contains(viewerId)) {
                showViewer(viewer, target);
            }
        }
    }

    private void hideViewer(Player viewer, Player target) {
        nametagsHook.setNametagVisible(target, viewer, false);
        PacketEvents.getAPI().getPlayerManager().sendPacket(viewer,
                new WrapperPlayServerDestroyEntities(target.getEntityId()));
    }

    private void showViewer(Player viewer, Player target) {
        viewer.hideEntity(plugin, target);
        viewer.showEntity(plugin, target);
        nametagsHook.setNametagVisible(target, viewer, true);
    }

    private void putState(VisibilityState state) {
        hiddenPlayers.put(state.playerId(), state);
        entitiesByWorld.computeIfAbsent(state.worldId(), ignored -> new ConcurrentHashMap<>())
                .put(state.entityId(), state);
    }

    private void replaceState(VisibilityState previous, VisibilityState replacement) {
        ConcurrentHashMap<Integer, VisibilityState> worldEntities =
                entitiesByWorld.get(previous.worldId());
        if (worldEntities != null) {
            worldEntities.replace(previous.entityId(), previous, replacement);
        }
        hiddenPlayers.replace(previous.playerId(), previous, replacement);
    }

    private void removeState(VisibilityState state) {
        hiddenPlayers.remove(state.playerId(), state);
        ConcurrentHashMap<Integer, VisibilityState> worldEntities =
                entitiesByWorld.get(state.worldId());
        if (worldEntities == null) {
            return;
        }
        worldEntities.remove(state.entityId(), state);
        if (worldEntities.isEmpty()) {
            entitiesByWorld.remove(state.worldId(), worldEntities);
        }
    }

    private void debug(Player player, String status) {
        if (plugin.getPluginConfig().debug()) {
            plugin.getLogger().info("[debug] " + player.getName() + " visibility=" + status
                    + ", world=" + player.getWorld().getName());
        }
    }

    private record VisibilityState(UUID playerId, UUID worldId, int entityId,
                                   Set<String> activeRegions, Set<UUID> exemptViewers) {
    }
}
