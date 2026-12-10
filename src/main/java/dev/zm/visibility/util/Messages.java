package dev.zm.visibility.util;

import dev.zm.visibility.config.PluginConfig;
import dev.zm.visibility.zMVisibility;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.logging.Level;

public final class Messages {
    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final String[] REQUIRED_KEYS = {
            "messages.enter", "messages.leave", "titles.enter", "titles.enter-subtitle",
            "titles.leave", "titles.leave-subtitle", "messages.players-only",
            "messages.no-bypass", "messages.toggle-state-on", "messages.toggle-state-off",
            "messages.toggle-result-on", "messages.toggle-result-off", "messages.usage-toggle",
            "messages.admin-no-permission", "messages.admin-reloaded",
            "messages.admin-unknown-subcommand", "messages.admin-empty-regions",
            "messages.admin-region-count", "messages.admin-region-entry",
            "messages.admin-help-title", "messages.admin-help-see", "messages.admin-help-reload",
            "messages.admin-help-list", "messages.admin-help-help",
            "messages.update-available", "titles.update-available"
    };
    private final zMVisibility plugin;
    private final PluginConfig config;
    private YamlConfiguration language;
    private Component enterMessage = Component.empty();
    private Component leaveMessage = Component.empty();
    private Title enterTitle;
    private Title leaveTitle;

    public Messages(zMVisibility plugin, PluginConfig config) {
        this.plugin = plugin;
        this.config = config;
        reload();
    }

    public void reload() {
        YamlConfiguration selected = loadLanguage(config.language());
        YamlConfiguration english = config.language().equals("EN") ? selected : null;
        for (String key : REQUIRED_KEYS) {
            if (selected.getString(key) == null) {
                plugin.getLogger().warning("Missing key '" + key + "' in Lang_" + config.language()
                        + ".yml; the English translation will be used.");
                if (english == null) {
                    english = loadLanguage("EN");
                }
                selected.set(key, english.getString(key, ""));
            }
        }
        language = selected;
        enterMessage = component("messages.enter");
        leaveMessage = component("messages.leave");
        enterTitle = title("titles.enter", "titles.enter-subtitle");
        leaveTitle = title("titles.leave", "titles.leave-subtitle");
    }

    private YamlConfiguration loadLanguage(String code) {
        String fileName = "Lang/Lang_" + code + ".yml";
        Path path = plugin.getDataFolder().toPath().resolve("Lang").resolve("Lang_" + code + ".yml");
        if (Files.notExists(path)) {
            plugin.saveResource(fileName, false);
        }
        YamlConfiguration result = new YamlConfiguration();
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            result.load(reader);
        } catch (IOException | org.bukkit.configuration.InvalidConfigurationException exception) {
            plugin.getLogger().log(Level.SEVERE, "No se pudo cargar " + fileName + ".", exception);
            throw new IllegalStateException("No se pudo cargar " + fileName, exception);
        }
        return result;
    }

    public void send(CommandSender recipient, String key) {
        send(recipient, key, Map.of());
    }

    public void send(CommandSender recipient, String key, Map<String, String> placeholders) {
        if (recipient == null) {
            return;
        }
        String message = language.getString("messages." + key, "");
        if (message.isBlank()) {
            return;
        }
        recipient.sendMessage(MINI_MESSAGE.deserialize(render(message, placeholders)));
    }

    private String render(String message, Map<String, String> placeholders) {
        String rendered = message.replace("{prefix}", config.prefix());
        for (Map.Entry<String, String> placeholder : placeholders.entrySet()) {
            rendered = rendered.replace("{" + placeholder.getKey() + "}",
                    MINI_MESSAGE.escapeTags(placeholder.getValue()));
        }
        return rendered;
    }

    public void sendEnter(Player player) {
        if (config.messagesEnabled()) {
            player.sendMessage(enterMessage);
        }
        notifyTransition(player, true);
    }

    public void sendLeave(Player player) {
        if (config.messagesEnabled()) {
            player.sendMessage(leaveMessage);
        }
        notifyTransition(player, false);
    }

    private void notifyTransition(Player player, boolean entering) {
        Title title = entering ? enterTitle : leaveTitle;
        if (config.titleEnabled() && title != null) {
            player.showTitle(title);
        }
        if (config.soundsEnabled()) {
            org.bukkit.Sound sound = entering
                    ? config.enterSound() : config.leaveSound();
            player.playSound(player.getLocation(), sound, config.soundVolume(), config.soundPitch());
        }
    }

    private Component component(String key) {
        String message = language.getString(key, "");
        return message.isBlank()
                ? Component.empty()
                : MINI_MESSAGE.deserialize(render(message, Map.of()));
    }

    private Title title(String titleKey, String subtitleKey) {
        String title = language.getString(titleKey, "");
        String subtitle = language.getString(subtitleKey, "");
        if (title.isBlank() && subtitle.isBlank()) {
            return null;
        }
        return Title.title(
                MINI_MESSAGE.deserialize(render(title, Map.of())),
                MINI_MESSAGE.deserialize(render(subtitle, Map.of())),
                Title.Times.times(
                        Duration.ofMillis(config.titleFadeIn() * 50L),
                        Duration.ofMillis(config.titleStay() * 50L),
                        Duration.ofMillis(config.titleFadeOut() * 50L)));
    }

    public void sendPlayersOnly(CommandSender sender) {
        send(sender, "players-only");
    }

    public void sendNoBypass(CommandSender sender) {
        send(sender, "no-bypass");
    }

    public void sendToggleState(CommandSender sender, boolean enabled) {
        send(sender, enabled ? "toggle-state-on" : "toggle-state-off");
    }

    public void sendToggleResult(CommandSender sender, boolean enabled) {
        send(sender, enabled ? "toggle-result-on" : "toggle-result-off");
    }

    public void sendUpdateAvailable(Player player, String currentVersion, String latestVersion) {
        send(player, "update-available",
                Map.of("current", currentVersion, "latest", latestVersion));
        String title = language.getString("titles.update-available", "");
        if (!title.isBlank()) {
            player.showTitle(Title.title(
                    MINI_MESSAGE.deserialize(render(title, Map.of())),
                    Component.empty(),
                    Title.Times.times(
                            Duration.ofMillis(config.titleFadeIn() * 50L),
                            Duration.ofMillis(config.titleStay() * 50L),
                            Duration.ofMillis(config.titleFadeOut() * 50L))));
        }
    }
}
