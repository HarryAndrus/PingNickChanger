package dev.teamnicks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Stores nicknames in config/teamnicknames.json and reloads automatically when the file changes,
 * so a teammate can drop in a shared file without restarting the game.
 */
public final class NickConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("teamnicknames.json");
    private static final long CHECK_INTERVAL_MS = 1000;

    /** real name (as typed) -> nickname */
    private static final Map<String, String> nicknames = new LinkedHashMap<>();

    /** The team's nicknames, written to the config file the first time the mod runs. */
    private static final Map<String, String> DEFAULT_NICKNAMES = new LinkedHashMap<>();
    static {
        DEFAULT_NICKNAMES.put("girlscout", "girlscout");
        DEFAULT_NICKNAMES.put("girlscoutalt", "Virm");
        DEFAULT_NICKNAMES.put("girlscoutalt1", "SofusJørgensen");
        DEFAULT_NICKNAMES.put("girlscoutalt2", "PayPalDeals");
        DEFAULT_NICKNAMES.put("girlscoutalt3", "Destined2Win");
        DEFAULT_NICKNAMES.put("girlscoutalt4", "4ktGabe");
        DEFAULT_NICKNAMES.put("girlscoutalt5", "Guma396");
        DEFAULT_NICKNAMES.put("girlscoutalt6", "VerifiedUsr");
        DEFAULT_NICKNAMES.put("girlscoutalt7", "LightGreyPanda");
        DEFAULT_NICKNAMES.put("girlscoutalt8", "G0Getter");
        DEFAULT_NICKNAMES.put("girlscoutalt9", "Dr4nk");
        DEFAULT_NICKNAMES.put("girlscoutalt10", "PottingUp");
        DEFAULT_NICKNAMES.put("girlscoutalt12", "PhaseRush");
        DEFAULT_NICKNAMES.put("chokeslammer", "Malen");
    }
    private static boolean enabled = true;
    /** How the replacement is shown. {nick} and {name} are substituted. */
    private static String format = "{nick}";
    /** Only swap names in pings, not chat/nametags/tab/scoreboard/holograms. */
    private static boolean pingsOnly = true;
    private static final List<String> DEFAULT_PING_MODS = List.of("cosmicpings");
    /** The CosmicSky official modpack draws pings from this package (and its scoreboard from another). */
    private static final List<String> DEFAULT_PING_CLASS_PREFIXES = List.of("com.example.mymod.modules.pings.");
    private static final List<String> DEFAULT_PING_KEYWORDS = List.of();
    /** Exact mod ids whose whole mod's on-screen text counts as a ping. */
    private static List<String> pingMods = DEFAULT_PING_MODS;
    /** Class-name prefixes whose on-screen text counts as a ping. */
    private static List<String> pingClassPrefixes = DEFAULT_PING_CLASS_PREFIXES;
    /** A chat message containing any of these words (ignoring case) counts as a ping message. */
    private static List<String> pingChatKeywords = DEFAULT_PING_KEYWORDS;

    /** real name -> beam colour as written ("light_blue", "#55AAFF") */
    private static final Map<String, String> pingColors = new LinkedHashMap<>();

    private static long lastModified = -1;
    private static long lastCheck = 0;

    private NickConfig() {}

    public static synchronized void load() {
        try {
            if (!Files.exists(FILE)) {
                // First run: write the team's built-in nickname list so it works straight away.
                nicknames.clear();
                nicknames.putAll(DEFAULT_NICKNAMES);
                save();
                TeamNicknames.LOGGER.info("[TeamNicknames] Created {} with {} default nickname(s)", FILE, nicknames.size());
                return;
            }
            String raw = Files.readString(FILE, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
            enabled = !root.has("enabled") || root.get("enabled").getAsBoolean();
            format = root.has("format") ? root.get("format").getAsString() : "{nick}";
            pingsOnly = !root.has("pingsOnly") || root.get("pingsOnly").getAsBoolean();
            pingMods = readList(root, "pingMods", DEFAULT_PING_MODS);
            pingClassPrefixes = readList(root, "pingClassPrefixes", DEFAULT_PING_CLASS_PREFIXES);
            pingChatKeywords = readList(root, "pingChatKeywords", DEFAULT_PING_KEYWORDS);
            nicknames.clear();
            if (root.has("nicknames")) {
                for (Map.Entry<String, com.google.gson.JsonElement> e : root.getAsJsonObject("nicknames").entrySet()) {
                    String name = e.getKey().trim();
                    String nick = e.getValue().getAsString();
                    if (!name.isEmpty() && !nick.isEmpty()) nicknames.put(name, nick);
                }
            }
            pingColors.clear();
            if (root.has("pingColors") && root.get("pingColors").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("pingColors").entrySet()) {
                    String name = e.getKey().trim();
                    String color = e.getValue().getAsString().trim();
                    if (name.isEmpty() || color.isEmpty()) continue;
                    if (PingColors.parse(color) == null) {
                        TeamNicknames.LOGGER.warn("[TeamNicknames] Unknown ping colour '{}' for {}", color, name);
                        continue;
                    }
                    pingColors.put(name, color);
                }
            }
            lastModified = Files.getLastModifiedTime(FILE).toMillis();
            TeamNicknames.LOGGER.info("[TeamNicknames] Loaded {} nickname(s), {} ping colour(s)", nicknames.size(), pingColors.size());
        } catch (Exception e) {
            TeamNicknames.LOGGER.error("[TeamNicknames] Could not read {} - keeping previous nicknames", FILE, e);
            try { lastModified = Files.getLastModifiedTime(FILE).toMillis(); } catch (IOException ignored) {}
        }
        NickReplacer.rebuild();
    }

    public static synchronized void save() {
        JsonObject root = new JsonObject();
        root.addProperty("enabled", enabled);
        root.addProperty("format", format);
        root.addProperty("pingsOnly", pingsOnly);
        root.add("pingMods", toArray(pingMods));
        root.add("pingClassPrefixes", toArray(pingClassPrefixes));
        root.add("pingChatKeywords", toArray(pingChatKeywords));
        JsonObject map = new JsonObject();
        nicknames.forEach(map::addProperty);
        root.add("nicknames", map);
        JsonObject colors = new JsonObject();
        pingColors.forEach(colors::addProperty);
        root.add("pingColors", colors);
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(root), StandardCharsets.UTF_8);
            lastModified = Files.getLastModifiedTime(FILE).toMillis();
        } catch (IOException e) {
            TeamNicknames.LOGGER.error("[TeamNicknames] Could not save {}", FILE, e);
        }
        NickReplacer.rebuild();
    }

    /** Cheap; called from the render path. Re-reads the file at most once a second if it changed. */
    public static void pollForChanges() {
        long now = System.currentTimeMillis();
        if (now - lastCheck < CHECK_INTERVAL_MS) return;
        lastCheck = now;
        try {
            if (Files.exists(FILE) && Files.getLastModifiedTime(FILE).toMillis() != lastModified) load();
        } catch (IOException ignored) {}
    }

    public static synchronized void put(String name, String nick) {
        remove(name, false);
        nicknames.put(name, nick);
        save();
    }

    public static synchronized boolean remove(String name) {
        return remove(name, true);
    }

    private static boolean remove(String name, boolean persist) {
        String lower = name.toLowerCase(Locale.ROOT);
        boolean removed = nicknames.keySet().removeIf(k -> k.toLowerCase(Locale.ROOT).equals(lower));
        if (removed && persist) save();
        return removed;
    }

    public static synchronized Map<String, String> snapshot() { return new LinkedHashMap<>(nicknames); }
    public static boolean isEnabled() { return enabled; }
    public static synchronized void setEnabled(boolean value) { enabled = value; save(); }
    public static String format() { return format; }
    public static boolean pingsOnly() { return pingsOnly; }

    static synchronized void rebuildPingColors() {
        Map<String, Integer> parsed = new LinkedHashMap<>();
        pingColors.forEach((name, color) -> parsed.put(name, PingColors.parse(color)));
        PingColors.set(parsed);
    }

    static synchronized void rebuildPingSources() {
        PingSources.rebuild(pingMods, pingClassPrefixes, pingChatKeywords);
    }

    private static List<String> readList(JsonObject root, String key, List<String> fallback) {
        if (!root.has(key) || !root.get(key).isJsonArray()) return fallback;
        List<String> out = new ArrayList<>();
        for (JsonElement e : root.getAsJsonArray(key)) {
            String s = e.getAsString().trim();
            if (!s.isEmpty()) out.add(s);
        }
        return List.copyOf(out);
    }

    private static JsonArray toArray(List<String> values) {
        JsonArray arr = new JsonArray();
        values.forEach(arr::add);
        return arr;
    }
    public static Path file() { return FILE; }
}
