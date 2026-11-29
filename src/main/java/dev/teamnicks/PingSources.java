package dev.teamnicks;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.minecraft.client.gui.components.ComponentRenderUtils;

import java.net.URL;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Decides whether a piece of text is "ping" text: drawn by a ping mod (CosmicPings by default),
 * or a chat message that contains one of the ping keywords.
 */
final class PingSources {
    enum Caller { PING_MOD, CHAT_WRAP, OTHER }

    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    private static final Map<Class<?>, Boolean> classCache = new ConcurrentHashMap<>();

    /** Lowercased ids/names of the ping mods, e.g. "cosmicpings". */
    private static volatile List<String> modKeys = List.of();
    /** Jar locations of the installed mods that matched {@link #modKeys}. */
    private static volatile Set<Path> modJars = Set.of();
    private static volatile List<String> chatKeywords = List.of();

    private PingSources() {}

    static void rebuild(List<String> pingMods, List<String> pingChatKeywords) {
        List<String> keys = new ArrayList<>();
        for (String m : pingMods) {
            String k = squash(m);
            if (!k.isEmpty()) keys.add(k);
        }
        List<String> words = new ArrayList<>();
        for (String w : pingChatKeywords) {
            String k = w.trim().toLowerCase(Locale.ROOT);
            if (!k.isEmpty()) words.add(k);
        }

        Set<Path> jars = new HashSet<>();
        List<String> found = new ArrayList<>();
        try {
            for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
                String id = squash(mod.getMetadata().getId());
                String name = squash(mod.getMetadata().getName());
                if (keys.stream().noneMatch(k -> id.contains(k) || name.contains(k))) continue;
                found.add(mod.getMetadata().getId());
                if (mod.getOrigin().getKind() == ModOrigin.Kind.PATH) {
                    for (Path p : mod.getOrigin().getPaths()) jars.add(normalize(p));
                }
            }
        } catch (Throwable t) {
            TeamNicknames.LOGGER.warn("[TeamNicknames] Could not look up installed mods; matching ping mods by class name only", t);
        }

        modKeys = List.copyOf(keys);
        modJars = Set.copyOf(jars);
        chatKeywords = List.copyOf(words);
        classCache.clear();
        TeamNicknames.LOGGER.info("[TeamNicknames] Ping mods found: {} (looking for {})", found.isEmpty() ? "none" : found, keys);
    }

    /** True if the chat message reads like a ping, e.g. "dr4nkalt1 pinged ...". */
    static boolean isPingMessage(String plain) {
        String lower = plain.toLowerCase(Locale.ROOT);
        for (String w : chatKeywords) if (lower.contains(w)) return true;
        return false;
    }

    /** Who is drawing or measuring the current text. The nearest match on the stack wins. */
    static Caller caller() {
        return WALKER.walk(frames -> frames
                .map(f -> {
                    Class<?> c = f.getDeclaringClass();
                    if (c == ComponentRenderUtils.class) return Caller.CHAT_WRAP;
                    if (isPingFrame(c, f.getMethodName())) return Caller.PING_MOD;
                    return null;
                })
                .filter(x -> x != null)
                .findFirst()
                .orElse(Caller.OTHER));
    }

    /** True if a ping mod is anywhere on the stack (used when CosmicPings adds a chat line itself). */
    static boolean calledFromPingMod() {
        return WALKER.walk(frames -> frames.anyMatch(f -> isPingFrame(f.getDeclaringClass(), f.getMethodName())));
    }

    private static boolean isPingFrame(Class<?> c, String method) {
        if (classCache.computeIfAbsent(c, PingSources::isPingClass)) return true;
        // Code a ping mod injects into Minecraft's own classes runs as a method named
        // like "handler$abc000$cosmicpings$render".
        if (method.indexOf('$') < 0) return false;
        String m = squash(method);
        for (String k : modKeys) if (m.contains(k)) return true;
        return false;
    }

    private static boolean isPingClass(Class<?> c) {
        if (c.getName().startsWith("dev.teamnicks.")) return false;
        String lower = c.getName().toLowerCase(Locale.ROOT);
        for (String k : modKeys) if (lower.contains(k)) return true;
        if (modJars.isEmpty()) return false;
        try {
            CodeSource src = c.getProtectionDomain().getCodeSource();
            URL url = src == null ? null : src.getLocation();
            return url != null && modJars.contains(normalize(Paths.get(url.toURI())));
        } catch (Throwable t) {
            return false;
        }
    }

    private static Path normalize(Path p) {
        try {
            return p.toAbsolutePath().normalize();
        } catch (Throwable t) {
            return p;
        }
    }

    private static String squash(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
