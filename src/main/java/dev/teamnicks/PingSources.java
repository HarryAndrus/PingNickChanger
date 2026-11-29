package dev.teamnicks;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.minecraft.client.gui.components.ComponentRenderUtils;

import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Decides whether a piece of text is "ping" text: drawn by a ping mod (CosmicPings by default),
 * or a chat message that contains one of the ping keywords.
 *
 * CosmicPings is obfuscated (its drawing code lives in classes named cp.a, cp.i, ...), so the
 * ping mod's code is recognised by the exact list of classes inside its jar, read at startup.
 */
final class PingSources {
    enum Caller { PING_MOD, CHAT_WRAP, OTHER }

    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    private static final Map<Class<?>, Boolean> classCache = new ConcurrentHashMap<>();

    /** Exact mod ids of the ping mods that are installed, e.g. "cosmicpings". */
    private static volatile List<String> modIds = List.of();
    /** Every class name inside the ping mods' jars. */
    private static volatile Set<String> modClasses = Set.of();
    /** Jar locations of the ping mods (fallback when the class list can't be read). */
    private static volatile Set<Path> modJars = Set.of();
    private static volatile List<String> chatKeywords = List.of();
    /** Class-name prefixes whose code counts as ping drawing, e.g. the Cosmic modpack's pings module. */
    private static volatile List<String> classPrefixes = List.of();

    private PingSources() {}

    static void rebuild(List<String> pingMods, List<String> pingClassPrefixes, List<String> pingChatKeywords) {
        List<String> prefixes = new ArrayList<>();
        for (String p : pingClassPrefixes) {
            String k = p.trim();
            if (!k.isEmpty()) prefixes.add(k);
        }
        classPrefixes = List.copyOf(prefixes);
        Set<String> wanted = new HashSet<>();
        for (String m : pingMods) {
            String k = m.trim().toLowerCase(Locale.ROOT);
            if (!k.isEmpty()) wanted.add(k);
        }
        List<String> words = new ArrayList<>();
        for (String w : pingChatKeywords) {
            String k = w.trim().toLowerCase(Locale.ROOT);
            if (!k.isEmpty()) words.add(k);
        }

        List<String> ids = new ArrayList<>();
        Set<String> classes = new HashSet<>();
        Set<Path> jars = new HashSet<>();
        try {
            for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
                String id = mod.getMetadata().getId().toLowerCase(Locale.ROOT);
                // Exact id match only: "cosmic" must not pull in e.g. cosmic-official-modpack.
                if (!wanted.contains(id)) continue;
                ids.add(id);
                collectClasses(mod, classes, jars);
            }
        } catch (Throwable t) {
            TeamNicknames.LOGGER.warn("[TeamNicknames] Could not look up installed mods", t);
        }

        modIds = List.copyOf(ids);
        modClasses = Set.copyOf(classes);
        modJars = Set.copyOf(jars);
        chatKeywords = List.copyOf(words);
        classCache.clear();
        TeamNicknames.LOGGER.info("[TeamNicknames] Ping mods found: {} ({} classes; looking for {}); ping class prefixes: {}",
                ids.isEmpty() ? "none" : ids, classes.size(), wanted, prefixes);
    }

    private static void collectClasses(ModContainer mod, Set<String> classes, Set<Path> jars) {
        try {
            for (Path root : mod.getRootPaths()) {
                try (Stream<Path> files = Files.walk(root)) {
                    files.forEach(p -> addClass(root.relativize(p).toString(), classes));
                }
            }
        } catch (Throwable t) {
            TeamNicknames.LOGGER.debug("[TeamNicknames] Could not list classes of {} via root paths", mod.getMetadata().getId(), t);
        }
        try {
            if (mod.getOrigin().getKind() == ModOrigin.Kind.PATH) {
                for (Path p : mod.getOrigin().getPaths()) {
                    jars.add(normalize(p));
                    if (Files.isRegularFile(p)) {
                        try (ZipFile zip = new ZipFile(p.toFile())) {
                            Enumeration<? extends ZipEntry> en = zip.entries();
                            while (en.hasMoreElements()) addClass(en.nextElement().getName(), classes);
                        }
                    }
                }
            }
        } catch (Throwable t) {
            TeamNicknames.LOGGER.debug("[TeamNicknames] Could not read jar of {}", mod.getMetadata().getId(), t);
        }
    }

    private static void addClass(String entry, Set<String> classes) {
        String e = entry.replace('\\', '/');
        if (!e.endsWith(".class") || e.startsWith("META-INF/")) return;
        if (e.startsWith("/")) e = e.substring(1);
        classes.add(e.substring(0, e.length() - ".class".length()).replace('/', '.'));
    }

    /** True if the chat message reads like a ping, e.g. "dr4nkalt1 pinged ...". */
    static boolean isPingMessage(String plain) {
        if (chatKeywords.isEmpty()) return false;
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
        String m = method.toLowerCase(Locale.ROOT);
        for (String id : modIds) if (m.contains("$" + id + "$")) return true;
        return false;
    }

    private static boolean isPingClass(Class<?> c) {
        String name = c.getName();
        if (name.startsWith("dev.teamnicks.")) return false;
        if (modClasses.contains(name)) return true;
        for (String prefix : classPrefixes) if (name.startsWith(prefix)) return true;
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
}
