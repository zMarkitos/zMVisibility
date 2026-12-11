package dev.zm.visibility.integration;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import com.sk89q.worldguard.protection.regions.RegionContainer;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import dev.zm.visibility.config.PluginConfig.RegionRef;
import org.bukkit.Location;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class WorldGuardRegionProvider implements RegionProvider {
    private final RegionQuery query;
    private volatile ConfiguredRegions configuredRegionCache;

    public WorldGuardRegionProvider() {
        RegionContainer container = WorldGuard.getInstance().getPlatform().getRegionContainer();
        query = container.createQuery();
    }

    @Override
    public Set<String> matchingRegions(Location location, List<RegionRef> configuredRegions) {
        if (location.getWorld() == null || configuredRegions.isEmpty()) {
            return Set.of();
        }

        ConfiguredRegions cache = configuredRegionCache;
        if (cache == null || cache.source() != configuredRegions) {
            Map<String, ConfiguredRegion> configuredById = new HashMap<>();
            for (int i = 0; i < configuredRegions.size(); i++) {
                RegionRef configured = configuredRegions.get(i);
                configuredById.putIfAbsent(configured.region().toLowerCase(Locale.ROOT),
                        new ConfiguredRegion(configured.region(), i));
            }
            cache = new ConfiguredRegions(configuredRegions, Map.copyOf(configuredById));
            configuredRegionCache = cache;
        }

        RegionMatch best = null;
        for (ProtectedRegion region : query.getApplicableRegions(BukkitAdapter.adapt(location))) {
            ConfiguredRegion configured = cache.byId().get(region.getId().toLowerCase(Locale.ROOT));
            int volume = region.isPhysicalArea() ? region.volume() : Integer.MAX_VALUE;
            RegionMatch candidate = new RegionMatch(
                    configured == null ? region.getId() : configured.region(),
                    configured == null ? Integer.MAX_VALUE : configured.order(),
                    configured != null, region.getPriority(), hierarchyDepth(region), volume);
            if (isHigherPriority(candidate, best)) {
                best = candidate;
            }
        }
        return best == null || !best.configured() ? Set.of() : Set.of(best.region());
    }

    private boolean isHigherPriority(RegionMatch candidate, RegionMatch current) {
        if (current == null) {
            return true;
        }
        if (candidate.priority() != current.priority()) {
            return candidate.priority() > current.priority();
        }
        if (candidate.hierarchyDepth() != current.hierarchyDepth()) {
            return candidate.hierarchyDepth() > current.hierarchyDepth();
        }
        if (candidate.volume() != current.volume()) {
            return candidate.volume() < current.volume();
        }
        if (candidate.configured() != current.configured()) {
            return candidate.configured();
        }
        return candidate.configOrder() < current.configOrder();
    }

    private int hierarchyDepth(ProtectedRegion region) {
        int depth = 0;
        ProtectedRegion parent = region.getParent();
        while (parent != null) {
            depth++;
            parent = parent.getParent();
        }
        return depth;
    }

    private record ConfiguredRegion(String region, int order) {
    }

    private record ConfiguredRegions(List<RegionRef> source, Map<String, ConfiguredRegion> byId) {
    }

    private record RegionMatch(String region, int configOrder, boolean configured, int priority,
                               int hierarchyDepth, int volume) {
    }
}
