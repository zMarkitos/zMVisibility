package dev.zm.visibility.config;

import dev.zm.visibility.zMVisibility;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class PluginConfig {
    private final zMVisibility plugin;
    private List<RegionRef> regions = List.of();
    private boolean messagesEnabled = true;
    private String language = "EN";
    private String prefix = "";
    private boolean titleEnabled = true;
    private int titleFadeIn = 10;
    private int titleStay = 40;
    private int titleFadeOut = 10;
    private boolean soundsEnabled = true;
    private Sound enterSound = Sound.ENTITY_EXPERIENCE_ORB_PICKUP;
    private Sound leaveSound = Sound.BLOCK_NOTE_BLOCK_PLING;
    private float soundVolume = 0.7F;
    private float soundPitch = 1.2F;
    private boolean debug;

    public PluginConfig(zMVisibility plugin) {
        this.plugin = plugin;
    }

    public void load() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();

        FileConfiguration config = plugin.getConfig();
        List<RegionRef> parsed = new ArrayList<>();
        for (String value : config.getStringList("regions")) {
            RegionRef region = parseRegion(value);
            if (region != null) {
                parsed.add(region);
            } else {
                plugin.getLogger().warning("Ignored an empty or invalid entry in 'regions'.");
            }
        }

        regions = Collections.unmodifiableList(parsed);
        String configuredLanguage = config.getString("language", "EN");
        language = configuredLanguage == null ? "EN" : configuredLanguage.trim().toUpperCase(Locale.ROOT);
        if (!language.equals("ES") && !language.equals("EN")) {
            plugin.getLogger().warning("Invalid language in 'language': " + language + ". English will be used.");
            language = "EN";
        }
        prefix = Objects.requireNonNullElse(config.getString("prefix"), "");
        messagesEnabled = config.getBoolean("messages.enabled", true);
        titleEnabled = config.getBoolean("title.enabled", true);
        titleFadeIn = nonNegativeInt(config, "title.fade-in", 10);
        titleStay = nonNegativeInt(config, "title.stay", 40);
        titleFadeOut = nonNegativeInt(config, "title.fade-out", 10);
        soundsEnabled = config.getBoolean("sounds.enabled", true);
        enterSound = readSound(config, "sounds.enter", "ENTITY_EXPERIENCE_ORB_PICKUP");
        leaveSound = readSound(config, "sounds.leave", "BLOCK_NOTE_BLOCK_PLING");
        soundVolume = readFloat(config, "sounds.volume", 0.7D, 0.0D, 1.0D);
        soundPitch = readFloat(config, "sounds.pitch", 1.2D, 0.0D, 2.0D);
        debug = config.getBoolean("debug", false);
    }

    private int nonNegativeInt(FileConfiguration config, String path, int defaultValue) {
        int value = config.getInt(path, defaultValue);
        if (value < 0) {
            plugin.getLogger().warning("Negative value for '" + path + "'. Using " + defaultValue + ".");
            return defaultValue;
        }
        return value;
    }

    private Sound readSound(FileConfiguration config, String path, String defaultValue) {
        String value = config.getString(path, defaultValue);
        try {
            return Sound.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException exception) {
            plugin.getLogger().warning("Invalid sound for '" + path + "': " + value
                    + ". Using " + defaultValue + ".");
            return Sound.valueOf(defaultValue);
        }
    }

    private float readFloat(FileConfiguration config, String path, double defaultValue,
                            double minimum, double maximum) {
        double value = config.getDouble(path, defaultValue);
        if (!Double.isFinite(value) || value < minimum || value > maximum) {
            plugin.getLogger().warning("Value out of range for '" + path + "'. Using " + defaultValue + ".");
            return (float) defaultValue;
        }
        return (float) value;
    }

    private static RegionRef parseRegion(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }

        String value = raw.trim();
        if (value.contains(":")) {
            return null;
        }
        return new RegionRef(value.toLowerCase(Locale.ROOT));
    }

    public List<RegionRef> regions() {
        return regions;
    }

    public boolean messagesEnabled() {
        return messagesEnabled;
    }

    public String language() {
        return language;
    }

    public String prefix() {
        return prefix;
    }

    public boolean titleEnabled() {
        return titleEnabled;
    }

    public int titleFadeIn() {
        return titleFadeIn;
    }

    public int titleStay() {
        return titleStay;
    }

    public int titleFadeOut() {
        return titleFadeOut;
    }

    public boolean soundsEnabled() {
        return soundsEnabled;
    }

    public Sound enterSound() {
        return enterSound;
    }

    public Sound leaveSound() {
        return leaveSound;
    }

    public float soundVolume() {
        return soundVolume;
    }

    public float soundPitch() {
        return soundPitch;
    }

    public boolean debug() {
        return debug;
    }

    public record RegionRef(String region) {
        public boolean matches(String regionId) {
            return region.equalsIgnoreCase(regionId);
        }

        @Override
        public String toString() {
            return region;
        }
    }
}
