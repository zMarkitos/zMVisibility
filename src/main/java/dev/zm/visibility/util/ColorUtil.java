package dev.zm.visibility.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;

public final class ColorUtil {
    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    private ColorUtil() {
    }

    public static Component colorize(String message) {
        return MINI_MESSAGE.deserialize(message);
    }
}
