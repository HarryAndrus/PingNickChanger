package dev.teamnicks;

import java.util.Locale;
import java.util.Map;

/**
 * Built-in per-player ping beam colours, keyed by real name (lower case). Not configurable:
 * to change them, edit this list and release a new build.
 */
public final class PingColors {
    private static final int YELLOW = 0xFFFF55;
    private static final int LIGHT_BLUE = 0x55AAFF;

    /** lower-case real name -> 0xRRGGBB */
    private static final Map<String, Integer> COLORS = Map.of(
            "girlscoutalt3", YELLOW,
            "girlscoutalt4", LIGHT_BLUE
    );

    /** Owner of the ping the modpack is drawing right now (render thread only). */
    private static String currentPlayer;

    private PingColors() {}

    public static void setCurrentPlayer(String name) {
        currentPlayer = name;
    }

    /** The built-in colour for the ping being drawn, or null to keep the modpack's colour. */
    public static Integer current() {
        String name = currentPlayer;
        if (name == null || !NickConfig.isEnabled()) return null;
        return COLORS.get(name.toLowerCase(Locale.ROOT));
    }
}
