package dev.teamnicks;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Does the actual name -> nickname swap on text that is about to be drawn. */
public final class NickReplacer {
    /** Text styled with this insertion is never rewritten (used for the /nicks command's own output). */
    public static final String RAW_MARKER = "teamnicknames:raw";

    private static final int CACHE_LIMIT = 4096;
    private static final Map<String, String> cache = new ConcurrentHashMap<>();
    private static volatile Pattern pattern = null;
    private static volatile Map<String, String> lookup = Map.of();

    private static final Object STOP = new Object();

    private NickReplacer() {}

    static void rebuild() {
        Map<String, String> snapshot = NickConfig.snapshot();
        cache.clear();
        if (snapshot.isEmpty()) {
            pattern = null;
            lookup = Map.of();
            return;
        }
        Map<String, String> newLookup = new HashMap<>();
        List<String> names = new ArrayList<>(snapshot.keySet());
        // Longest first so "alt10" wins over "alt1".
        names.sort(Comparator.comparingInt(String::length).reversed());
        StringBuilder alternation = new StringBuilder();
        String fmt = NickConfig.format();
        for (String name : names) {
            if (alternation.length() > 0) alternation.append('|');
            alternation.append(Pattern.quote(name));
            String shown = fmt.replace("{nick}", snapshot.get(name)).replace("{name}", name);
            newLookup.put(name.toLowerCase(Locale.ROOT), shown);
        }
        lookup = newLookup;
        // Whole-name matches only: "alt1" must not hit "dr4nkalt1" or "alt12".
        pattern = Pattern.compile("(?<![A-Za-z0-9_])(?:" + alternation + ")(?![A-Za-z0-9_])", Pattern.CASE_INSENSITIVE);
    }

    private static boolean active() {
        NickConfig.pollForChanges();
        return NickConfig.isEnabled() && pattern != null;
    }

    public static String replace(String s) {
        Pattern p = pattern;
        if (p == null || s == null || s.isEmpty()) return s;
        String cached = cache.get(s);
        if (cached != null) return cached;

        Matcher m = p.matcher(s);
        String result;
        if (!m.find()) {
            result = s;
        } else {
            StringBuilder sb = new StringBuilder(s.length() + 16);
            Map<String, String> lk = lookup;
            do {
                String nick = lk.getOrDefault(m.group().toLowerCase(Locale.ROOT), m.group());
                m.appendReplacement(sb, Matcher.quoteReplacement(nick));
            } while (m.find());
            m.appendTail(sb);
            result = sb.toString();
        }
        if (cache.size() > CACHE_LIMIT) cache.clear();
        cache.put(s, result);
        return result;
    }

    private static boolean isRaw(Style style) {
        return RAW_MARKER.equals(style.getInsertion());
    }

    /** Returns the same object when nothing needs changing, so untouched text costs almost nothing. */
    public static FormattedText apply(FormattedText text) {
        if (text == null || !active()) return text;

        Optional<Object> hit = text.visit((style, part) -> {
            if (!isRaw(style) && !replace(part).equals(part)) return Optional.of(STOP);
            return Optional.empty();
        }, Style.EMPTY);
        if (hit.isEmpty()) return text;

        MutableComponent out = Component.empty();
        text.visit((style, part) -> {
            out.append(Component.literal(isRaw(style) ? part : replace(part)).setStyle(style));
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }
}
