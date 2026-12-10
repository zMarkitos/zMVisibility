package dev.zm.visibility.manager;

import dev.zm.visibility.config.PluginConfig;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.Locale;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class BypassManager {
    public static final String BYPASS_ALL = "zmvisibility.bypass.*";
    private static final String BYPASS_PREFIX = "zmvisibility.bypass.";

    private final NamespacedKey toggleKey;
    private final Map<UUID, Boolean> viewerToggle = new ConcurrentHashMap<>();

    public BypassManager(Plugin plugin) {
        toggleKey = new NamespacedKey(plugin, "ver-invisibles");
    }

    public boolean hasAnyBypass(Player player, PluginConfig config) {
        if (player.hasPermission(BYPASS_ALL)) {
            return true;
        }
        for (PluginConfig.RegionRef region : config.regions()) {
            if (player.hasPermission(BYPASS_PREFIX + region.region())) {
                return true;
            }
        }
        return false;
    }

    public Set<String> bypassPermissions(Player player, Set<String> activeRegions) {
        if (player.hasPermission(BYPASS_ALL)) {
            return Set.of(BYPASS_ALL);
        }
        Set<String> permissions = new HashSet<>();
        for (String region : activeRegions) {
            String permission = BYPASS_PREFIX + region.toLowerCase(Locale.ROOT);
            if (player.hasPermission(permission)) {
                permissions.add(permission);
            }
        }
        return permissions.isEmpty() ? Set.of() : Set.copyOf(permissions);
    }

    public Set<String> effectiveRegions(Player player, Set<String> matchingRegions) {
        if (matchingRegions.isEmpty()) {
            return Set.of();
        }
        if (player.hasPermission(BYPASS_ALL)) {
            return Set.of();
        }
        Set<String> effective = null;
        for (String region : matchingRegions) {
            if (player.hasPermission(BYPASS_PREFIX + region.toLowerCase(Locale.ROOT))) {
                if (effective == null) {
                    effective = new HashSet<>(matchingRegions);
                }
                effective.remove(region);
            }
        }
        if (effective == null) {
            return matchingRegions;
        }
        return effective.isEmpty() ? Set.of() : Set.copyOf(effective);
    }

    public boolean isExempt(Player viewer, Set<String> activeRegions) {
        if (!isToggleOn(viewer.getUniqueId())) {
            return false;
        }
        if (viewer.hasPermission(BYPASS_ALL)) {
            return true;
        }
        for (String region : activeRegions) {
            if (!viewer.hasPermission(BYPASS_PREFIX + region.toLowerCase(Locale.ROOT))) {
                return false;
            }
        }
        return true;
    }

    public boolean isToggleOn(UUID playerId) {
        return viewerToggle.getOrDefault(playerId, false);
    }

    public void load(Player player) {
        Boolean stored = player.getPersistentDataContainer().get(toggleKey, PersistentDataType.BOOLEAN);
        viewerToggle.put(player.getUniqueId(), stored != null && stored);
    }

    public void setToggle(Player player, boolean value) {
        viewerToggle.put(player.getUniqueId(), value);
        player.getPersistentDataContainer().set(toggleKey, PersistentDataType.BOOLEAN, value);
    }

    public void unload(UUID playerId) {
        viewerToggle.remove(playerId);
    }
}
