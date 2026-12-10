package dev.zm.visibility.manager;

import dev.zm.visibility.config.PluginConfig;
import dev.zm.visibility.integration.RegionProvider;
import org.bukkit.Location;

import java.util.Set;

public final class RegionService {
    private final PluginConfig config;
    private final RegionProvider provider;

    public RegionService(PluginConfig config, RegionProvider provider) {
        this.config = config;
        this.provider = provider;
    }

    public Set<String> matchingRegions(Location location) {
        if (provider == null || location == null) {
            return Set.of();
        }
        return provider.matchingRegions(location, config.regions());
    }
}
