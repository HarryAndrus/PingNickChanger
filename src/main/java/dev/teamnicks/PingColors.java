package dev.teamnicks;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Per-player ping beam colours (config "pingColors"), keyed by real name, ignoring capital letters. */
public final class PingColors {
    private static final Map<String, Integer> NAMED = new HashMap<>();
    static {
        NAMED.put("black", 0x000000);
        NAMED.put("dark_blue", 0x0000AA);
        NAMED.put("dark_green", 0x00AA00);
        NAMED.put("dark_aqua", 0x00AAAA);
        NAMED.put("dark_red", 0xAA0000);
        NAMED.put("dark_purple", 0xAA00AA);
        NAMED.put("gold", 0xFFAA00);
        NAMED.put("gray", 0xAAAAAA);
        NAMED.put("grey", 0xAAAAAA);
        NAMED.put("dark_gray", 0x555555);
        NAMED.put("dark_grey", 0x555555);
        NAMED.put("blue", 0x5555FF);
        NAMED.put("green", 0x55FF55);
        NAMED.put("aqua", 0x55FFFF);
        NAMED.put("red", 0xFF5555);
        NAMED.put("light_purple", 0xFF55FF);
        NAMED.put("pink", 0xFF55FF);
        NAMED.put("yellow", 0xFFFF55);
        NAMED.put("white", 0xFFFFFF);
        NAMED.put("light_blue", 0x55AAFF);
        NAMED.put("orange", 0xFF8800);
        NAMED.put("purple", 0xAA55FF);
    }

    /** lower-case real name -> 0xRRGGBB */
    private static volatile Map<String, Integer> colors = Map.of();
    /** Owner of the ping the modpack is drawing right now (render thread only). */
    private static String currentPlayer;

    private PingColors() {}

    /** Parses "light_blue", "aqua", "#55AAFF" or "55AAFF". Returns null if not understood. */
    public static Integer parse(String value) {
        if (value == null) return null;
        String v = value.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        Integer named = NAMED.get(v);
        if (named != null) return named;
        if (v.startsWith("#")) v = v.substring(1);
        if (v.startsWith("0x")) v = v.substring(2);
        if (v.length() != 6) return null;
        try {
            return Integer.parseInt(v, 16);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static void set(Map<String, Integer> byName) {
        Map<String, Integer> lower = new HashMap<>();
        byName.forEach((k, v) -> lower.put(k.toLowerCase(Locale.ROOT), v));
        colors = Map.copyOf(lower);
    }

    public static void setCurrentPlayer(String name) {
        currentPlayer = name;
    }

    /** The configured colour for the ping being drawn, or null to keep the modpack's colour. */
    public static Integer current() {
        String name = currentPlayer;
        if (name == null || !NickConfig.isEnabled()) return null;
        return colors.get(name.toLowerCase(Locale.ROOT));
    }
}
