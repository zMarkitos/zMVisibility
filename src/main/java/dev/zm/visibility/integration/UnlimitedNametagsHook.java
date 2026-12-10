package dev.zm.visibility.integration;

import dev.zm.visibility.manager.VisibilityManager;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.EventExecutor;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

public final class UnlimitedNametagsHook {
    private static final String PLUGIN_NAME = "UnlimitedNameTags";
    private static final String API_CLASS =
            "org.alexdev.unlimitednametags.api.UNTPaperAPI";
    private static final String NAMETAG_MANAGER_CLASS =
            "org.alexdev.unlimitednametags.api.UntNametagManagerPaper";
    private static final String NAMETAG_DISPLAY_CLASS =
            "org.alexdev.unlimitednametags.api.UntNametagDisplay";
    private static final String VISIBILITY_EVENT_CLASS =
            "org.alexdev.unlimitednametags.api.event.PlayerNametagVisibilityEvent";

    private final JavaPlugin plugin;
    private final AtomicBoolean apiActive = new AtomicBoolean();
    private final AtomicBoolean eventActive = new AtomicBoolean();
    private Object nametagManager;
    private Method getPacketDisplayText;
    private Method hideFromPlayer;
    private Method showToPlayer;
    private Class<? extends Event> visibilityEventType;
    private Method getOwner;
    private Method getViewer;
    private Method setVisible;

    public UnlimitedNametagsHook(JavaPlugin plugin) {
        this.plugin = plugin;
        initialize();
    }

    private void initialize() {
        Plugin nametagsPlugin = plugin.getServer().getPluginManager().getPlugin(PLUGIN_NAME);
        if (nametagsPlugin == null || !nametagsPlugin.isEnabled()) {
            return;
        }

        ClassLoader classLoader = nametagsPlugin.getClass().getClassLoader();
        try {
            Class<?> apiClass = Class.forName(API_CLASS, false, classLoader);
            Object api = apiClass.getMethod("getInstance").invoke(null);
            nametagManager = apiClass.getMethod("nametagManager").invoke(api);

            Class<?> managerClass = Class.forName(NAMETAG_MANAGER_CLASS, false, classLoader);
            getPacketDisplayText = managerClass.getMethod("getPacketDisplayText", Player.class);

            Class<?> displayClass = Class.forName(NAMETAG_DISPLAY_CLASS, false, classLoader);
            hideFromPlayer = displayClass.getMethod("hideFromPlayer", Player.class);
            showToPlayer = displayClass.getMethod("showToPlayer", Player.class);
            apiActive.set(true);
        } catch (ClassNotFoundException | NoSuchMethodException | IllegalAccessException
                 | InvocationTargetException | LinkageError exception) {
            logFailure("UnlimitedNameTags nametag API is unavailable; custom nametags "
                    + "cannot be hidden automatically.", exception);
            return;
        }

        try {
            Class<?> eventClass = Class.forName(VISIBILITY_EVENT_CLASS, false, classLoader);
            if (!Event.class.isAssignableFrom(eventClass)) {
                throw new IllegalStateException("The visibility event is not a Bukkit event.");
            }

            @SuppressWarnings("unchecked")
            Class<? extends Event> eventType = (Class<? extends Event>) eventClass;
            visibilityEventType = eventType;
            getOwner = eventClass.getMethod("getOwner");
            getViewer = eventClass.getMethod("getViewer");
            setVisible = eventClass.getMethod("setVisible", boolean.class);
            eventActive.set(true);
        } catch (ClassNotFoundException | NoSuchMethodException | IllegalArgumentException
                 | IllegalStateException | LinkageError exception) {
            plugin.getLogger().log(Level.WARNING,
                    "UnlimitedNameTags does not expose its visibility event. "
                            + "Existing nametags will still be hidden on region and bypass changes.",
                    exception);
        }
    }

    public void registerVisibilityListener(VisibilityManager visibilityManager) {
        if (!eventActive.get()) {
            return;
        }

        Listener listener = new Listener() { };
        EventExecutor executor = (ignored, event) -> handleVisibilityEvent(event, visibilityManager);
        try {
            plugin.getServer().getPluginManager().registerEvent(
                    visibilityEventType, listener, EventPriority.HIGHEST, executor, plugin, false);
            plugin.getLogger().info("UnlimitedNameTags visibility integration enabled.");
        } catch (IllegalArgumentException | IllegalStateException exception) {
            eventActive.set(false);
            logFailure("Could not register the UnlimitedNameTags visibility event.", exception);
        }
    }

    public void setNametagVisible(Player owner, Player viewer, boolean visible) {
        if (!apiActive.get()) {
            return;
        }

        try {
            Object displaysValue = getPacketDisplayText.invoke(nametagManager, owner);
            if (!(displaysValue instanceof Iterable<?> displays)) {
                throw new IllegalStateException(
                        "UnlimitedNameTags returned an invalid display collection.");
            }
            Method operation = visible ? showToPlayer : hideFromPlayer;
            for (Object display : displays) {
                operation.invoke(display, viewer);
            }
        } catch (IllegalAccessException | InvocationTargetException
                 | IllegalArgumentException | IllegalStateException exception) {
            if (apiActive.compareAndSet(true, false)) {
                logFailure("UnlimitedNameTags nametag operations stopped after an API error.",
                        exception);
            }
        }
    }

    private void handleVisibilityEvent(Event event, VisibilityManager visibilityManager) {
        if (!eventActive.get()) {
            return;
        }
        try {
            Object ownerValue = getOwner.invoke(event);
            Object viewerValue = getViewer.invoke(event);
            if (!(ownerValue instanceof Player owner)
                    || !(viewerValue instanceof Player viewer)) {
                throw new IllegalStateException(
                        "The visibility event did not provide Bukkit players.");
            }
            if (visibilityManager.shouldHideFrom(viewer.getUniqueId(), owner.getUniqueId())) {
                setVisible.invoke(event, false);
            }
        } catch (IllegalAccessException | InvocationTargetException
                 | IllegalArgumentException | IllegalStateException exception) {
            if (eventActive.compareAndSet(true, false)) {
                logFailure("UnlimitedNameTags visibility checks stopped after an API error.",
                        exception);
            }
        }
    }

    private void logFailure(String message, Throwable exception) {
        Throwable cause = exception instanceof InvocationTargetException invocation
                && invocation.getCause() != null
                ? invocation.getCause()
                : exception;
        plugin.getLogger().log(Level.WARNING, message, cause);
    }
}
