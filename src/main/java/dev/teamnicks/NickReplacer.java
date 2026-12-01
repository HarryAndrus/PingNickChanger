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

    private NickReplacer() {}

    static void rebuild() {
        NickConfig.rebuildPingSources();
        NickConfig.rebuildPingColors();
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
        // A colour code right before the name ("§fdr4nkalt1") counts as a boundary.
        pattern = Pattern.compile("(?:(?<=§.)|(?<![A-Za-z0-9_]))(?:" + alternation + ")(?![A-Za-z0-9_])",
                Pattern.CASE_INSENSITIVE);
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

    /** True when the swap should happen for text being drawn/measured right now. */
    private static boolean drawnByPingMod() {
        return !NickConfig.pingsOnly() || PingSources.caller() == PingSources.Caller.PING_MOD;
    }

    /**
     * Styled text about to be drawn or measured. With pingsOnly on (the default), only text a ping
     * mod draws itself is swapped: nametags, holograms, the tab list and the scoreboard keep real
     * names. Returns the same object when nothing needs changing.
     */
    public static FormattedText apply(FormattedText text) {
        if (text == null || !active()) return text;
        FormattedText out = rewrite(text);
        if (out == text || !drawnByPingMod()) return text;
        return out;
    }

    /**
     * A plain string about to be drawn or measured (the Cosmic modpack draws its ping labels this way,
     * e.g. "girlscoutalt9" above "8 blocks"). Same rules as {@link #apply}.
     */
    public static String applyToString(String s) {
        if (s == null || s.isEmpty() || !active()) return s;
        String out = replace(s);
        if (out.equals(s) || !drawnByPingMod()) return s;
        return out;
    }

    /**
     * A whole chat message, just before the chat box wraps it into lines. Swapped only if it was added
     * to chat by a ping mod itself, or contains one of the pingChatKeywords (none by default).
     */
    public static FormattedText applyToChatMessage(FormattedText text) {
        if (!NickConfig.pingsOnly()) return text; // apply() already handles every line
        if (text == null || !active()) return text;
        FormattedText out = rewrite(text);
        if (out == text) return text;
        if (!PingSources.isPingMessage(text.getString()) && !PingSources.calledFromPingMod()) return text;
        return out;
    }

    /**
     * Swaps names across the whole text, even when a name is split over several differently
     * coloured pieces. A swapped name takes the style of its first letter.
     * Returns the same object when nothing matched.
     */
    private static FormattedText rewrite(FormattedText text) {
        Pattern p = pattern;
        if (p == null) return text;
        List<Style> styles = new ArrayList<>();
        List<String> parts = new ArrayList<>();
        StringBuilder all = new StringBuilder();
        text.visit((style, part) -> {
            if (!part.isEmpty()) {
                styles.add(style);
                parts.add(part);
                all.append(part);
            }
            return Optional.empty();
        }, Style.EMPTY);
        String full = all.toString();
        if (replace(full).equals(full)) return text;

        // Style and "raw" flag for every character.
        int n = full.length();
        Style[] charStyle = new Style[n];
        int pos = 0;
        for (int i = 0; i < parts.size(); i++) {
            for (int k = 0; k < parts.get(i).length(); k++) charStyle[pos++] = styles.get(i);
        }

        MutableComponent out = Component.empty();
        Map<String, String> lk = lookup;
        Matcher m = p.matcher(full);
        int last = 0;
        boolean changed = false;
        while (m.find()) {
            boolean raw = false;
            for (int i = m.start(); i < m.end(); i++) if (isRaw(charStyle[i])) { raw = true; break; }
            if (raw) continue;
            appendRange(out, full, charStyle, last, m.start());
            String nick = lk.getOrDefault(m.group().toLowerCase(Locale.ROOT), m.group());
            out.append(Component.literal(nick).setStyle(charStyle[m.start()]));
            last = m.end();
            changed = true;
        }
        if (!changed) return text;
        appendRange(out, full, charStyle, last, n);
        return out;
    }

    /** Appends full[from, to) keeping each run of characters in its original style. */
    private static void appendRange(MutableComponent out, String full, Style[] charStyle, int from, int to) {
        int i = from;
        while (i < to) {
            int j = i + 1;
            while (j < to && charStyle[j] == charStyle[i]) j++;
            out.append(Component.literal(full.substring(i, j)).setStyle(charStyle[i]));
            i = j;
        }
    }
}
