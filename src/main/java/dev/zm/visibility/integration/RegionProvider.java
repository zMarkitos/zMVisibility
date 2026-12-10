package dev.zm.visibility.integration;

import dev.zm.visibility.config.PluginConfig.RegionRef;
import org.bukkit.Location;

import java.util.List;
import java.util.Set;

public interface RegionProvider {
    Set<String> matchingRegions(Location location, List<RegionRef> configuredRegions);
}
