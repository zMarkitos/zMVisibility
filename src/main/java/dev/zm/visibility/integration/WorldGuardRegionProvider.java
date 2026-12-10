package dev.zm.visibility.integration;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.regions.RegionContainer;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import dev.zm.visibility.config.PluginConfig.RegionRef;
import org.bukkit.Location;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class WorldGuardRegionProvider implements RegionProvider {
    private final RegionQuery query;

    public WorldGuardRegionProvider() {
        RegionContainer container = WorldGuard.getInstance().getPlatform().getRegionContainer();
        query = container.createQuery();
    }

    @Override
    public Set<String> matchingRegions(Location location, List<RegionRef> configuredRegions) {
        if (location.getWorld() == null || configuredRegions.isEmpty()) {
            return Set.of();
        }

        Set<String> matches = null;
        for (var region : query.getApplicableRegions(BukkitAdapter.adapt(location))) {
            for (RegionRef configured : configuredRegions) {
                if (configured.matches(region.getId())) {
                    if (matches == null) {
                        matches = new HashSet<>();
                    }
                    matches.add(configured.region());
                    break;
                }
            }
        }
        return matches == null ? Set.of() : Set.copyOf(matches);
    }
}
