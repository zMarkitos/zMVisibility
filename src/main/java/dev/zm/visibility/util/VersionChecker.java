package dev.zm.visibility.util;

import dev.zm.visibility.zMVisibility;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class VersionChecker implements Listener {
    private static final String RESOURCE_ID = "134087";
    private static final String UPDATE_URL =
            "https://api.spigotmc.org/legacy/update.php?resource=" + RESOURCE_ID;
    private static final String ADMIN_PERMISSION = "zmvisibility.admin";
    private static final int CONNECT_TIMEOUT_MILLIS = 5000;
    private static final int READ_TIMEOUT_MILLIS = 5000;
    private static final int MAX_RESPONSE_BYTES = 128;
    private static final Pattern VERSION_PATTERN = Pattern.compile(
            "^[vV]?(\\d+(?:\\.\\d+)*)(?:-([0-9A-Za-z.-]+))?(?:\\+[0-9A-Za-z.-]+)?$");

    private final zMVisibility plugin;
    private final Messages messages;
    private volatile String latestVersion;

    public VersionChecker(zMVisibility plugin, Messages messages) {
        this.plugin = plugin;
        this.messages = messages;
    }

    public void checkForUpdates() {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String latestVersion;
            try {
                latestVersion = fetchLatestVersion();
            } catch (IOException exception) {
                plugin.getLogger().log(Level.WARNING,
                        "Could not check for updates from SpigotMC.", exception);
                return;
            }

            String currentVersion = plugin.getDescription().getVersion();
            try {
                if (compareVersions(latestVersion, currentVersion) <= 0 || !plugin.isEnabled()) {
                    return;
                }
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().log(Level.WARNING,
                        "Could not compare plugin version '" + currentVersion
                                + "' with SpigotMC version '" + latestVersion + "'.", exception);
                return;
            }

            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!plugin.isEnabled()) {
                    return;
                }
                this.latestVersion = latestVersion;
                notifyOnlineAdmins(currentVersion, latestVersion);
                plugin.getLogger().info("A new version is available: " + latestVersion
                        + " (current: " + currentVersion + ").");
            });
        });
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        String availableVersion = latestVersion;
        Player player = event.getPlayer();
        if (availableVersion != null && player.hasPermission(ADMIN_PERMISSION)) {
            messages.sendUpdateAvailable(player,
                    plugin.getDescription().getVersion(), availableVersion);
        }
    }

    private void notifyOnlineAdmins(String currentVersion, String availableVersion) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.hasPermission(ADMIN_PERMISSION)) {
                messages.sendUpdateAvailable(player, currentVersion, availableVersion);
            }
        }
    }

    private String fetchLatestVersion() throws IOException {
        HttpURLConnection connection = (HttpURLConnection) URI.create(UPDATE_URL).toURL().openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
        connection.setReadTimeout(READ_TIMEOUT_MILLIS);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("User-Agent",
                "zMVisibility/" + plugin.getDescription().getVersion());
        try {
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("SpigotMC returned HTTP " + status + ".");
            }

            byte[] response;
            try (InputStream input = connection.getInputStream()) {
                response = input.readNBytes(MAX_RESPONSE_BYTES + 1);
            }
            if (response.length > MAX_RESPONSE_BYTES) {
                throw new IOException("SpigotMC returned an oversized version response.");
            }

            String version = new String(response, StandardCharsets.UTF_8).trim();
            parseVersion(version);
            return version;
        } finally {
            connection.disconnect();
        }
    }

    private static int compareVersions(String first, String second) {
        Version left = parseVersion(first);
        Version right = parseVersion(second);
        int coreLength = Math.max(left.core().size(), right.core().size());
        for (int i = 0; i < coreLength; i++) {
            BigInteger leftPart = i < left.core().size() ? left.core().get(i) : BigInteger.ZERO;
            BigInteger rightPart = i < right.core().size() ? right.core().get(i) : BigInteger.ZERO;
            int comparison = leftPart.compareTo(rightPart);
            if (comparison != 0) {
                return comparison;
            }
        }

        if (left.prerelease().isEmpty() || right.prerelease().isEmpty()) {
            return Boolean.compare(right.prerelease().isEmpty(), left.prerelease().isEmpty());
        }
        int prereleaseLength = Math.min(left.prerelease().size(), right.prerelease().size());
        for (int i = 0; i < prereleaseLength; i++) {
            String leftPart = left.prerelease().get(i);
            String rightPart = right.prerelease().get(i);
            boolean leftNumeric = leftPart.matches("\\d+");
            boolean rightNumeric = rightPart.matches("\\d+");
            int comparison;
            if (leftNumeric && rightNumeric) {
                comparison = new BigInteger(leftPart).compareTo(new BigInteger(rightPart));
            } else if (leftNumeric != rightNumeric) {
                comparison = leftNumeric ? -1 : 1;
            } else {
                comparison = leftPart.toLowerCase(Locale.ROOT)
                        .compareTo(rightPart.toLowerCase(Locale.ROOT));
            }
            if (comparison != 0) {
                return comparison;
            }
        }
        return Integer.compare(left.prerelease().size(), right.prerelease().size());
    }

    private static Version parseVersion(String value) {
        Matcher matcher = VERSION_PATTERN.matcher(value);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Invalid semantic version: " + value);
        }

        List<BigInteger> core = new ArrayList<>();
        for (String part : matcher.group(1).split("\\.")) {
            core.add(new BigInteger(part));
        }
        List<String> prerelease = matcher.group(2) == null
                ? List.of()
                : List.of(matcher.group(2).split("\\."));
        return new Version(List.copyOf(core), prerelease);
    }

    private record Version(List<BigInteger> core, List<String> prerelease) {
    }
}
