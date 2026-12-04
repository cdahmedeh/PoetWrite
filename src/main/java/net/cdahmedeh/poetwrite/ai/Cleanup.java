/**
 * PoetWrite - A Poetry Writing Application
 * Copyright (C) 2026 Ahmed El-Hajjar
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */


package net.cdahmedeh.poetwrite.ai;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Turns what a model replies into what was asked for. Small models wrap
 * poems in chatter ("Here's a stanza:"), Markdown (**bold**, "1."),
 * quotes, and notes on their own work ("(8 syllables)"); this takes all
 * that off and keeps the poem.
 */
public final class Cleanup {
    private Cleanup() {}

    private static final Pattern CHATTER = Pattern.compile(
            "^(here('s| is| are)|sure|okay|ok[,.!]|certainly|of course|absolutely|i hope|i've|i have|let me|this (poem|stanza|line|version)"
                    + "|these (lines|are)|note:|notes:|explanation|feel free|would you like|i tried|alternatively|rewritten|revised|new line:"
                    + "|option \\d|version \\d|in this|the (poem|stanza|line) (now|uses|keeps)).*", Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMBERING = Pattern.compile("^(\\d+[.):]|[-*\u2022]|>|#+)\\s+");
    private static final Pattern LINE_LABEL = Pattern.compile("^(line|stanza|verse)\\s*\\d+\\s*[:.\u2013-]\\s*", Pattern.CASE_INSENSITIVE);
    private static final Pattern SELF_NOTE = Pattern.compile("\\s*[(\\[](\\d+\\s*syllables?|[A-H]|rhymes? with [^)\\]]*|[xX/ ]{4,})[)\\]]\\s*$");
    private static final Pattern TITLE = Pattern.compile("^\\**\\s*title\\s*:\\s*(.+?)\\s*\\**$", Pattern.CASE_INSENSITIVE);

    /** One line of verse: the first that isn't chatter. */
    public static String line(String reply) {
        for (String raw : reply.split("\n")) {
            String line = clean(raw);
            if (!line.isEmpty() && !isChatter(line) && !isLabel(line)) return line;
        }
        return "";
    }

    /**
     * Stanzas: groups of lines split by blank lines, chatter dropped. A
     * group's first line may be a section label in brackets, "[Chorus]".
     */
    public static List<List<String>> stanzas(String reply) {
        List<List<String>> stanzas = new ArrayList<>();
        List<String> current = new ArrayList<>();
        for (String raw : reply.split("\n")) {
            String line = clean(raw);
            if (line.isEmpty() || line.equals("---") || line.equals("***")) {
                if (!current.isEmpty()) { stanzas.add(current); current = new ArrayList<>(); }
                continue;
            }
            if (isLabel(line)) {
                // A label starts a new stanza.
                if (!current.isEmpty()) { stanzas.add(current); current = new ArrayList<>(); }
                current.add(normalLabel(line));
                continue;
            }
            if (isChatter(line) || TITLE.matcher(raw.strip()).matches()) continue;
            current.add(line);
        }
        if (!current.isEmpty()) stanzas.add(current);
        stanzas.removeIf(s -> s.size() == 1 && isLabel(s.get(0)));
        return stanzas;
    }

    /** "Title: The Salt Road" in a reply, without the label, or null. */
    public static String title(String reply) {
        for (String raw : reply.split("\n")) {
            var m = TITLE.matcher(raw.strip());
            if (m.matches()) return unquote(m.group(1).replace("*", "").strip());
        }
        return null;
    }

    /** A list: one item a line, numbering and bullets off, no repeats. */
    public static List<String> items(String reply, int most) {
        Set<String> items = new LinkedHashSet<>();
        String[] lines = reply.split("\n");
        // One line of commas: "light, glow, gleam".
        if (lines.length == 1 && reply.contains(",")) lines = reply.split(",");
        for (String raw : lines) {
            String item = clean(raw);
            item = item.replaceAll("\\s+[\u2013\u2014-]\\s+.*$", "").replaceAll(":$", "");    // "word — because..."
            if (item.isEmpty() || isChatter(item) || isLabel(item)) continue;
            items.add(item);
            if (items.size() >= most) break;
        }
        return new ArrayList<>(items);
    }

    /** Prose, for answers: Markdown emphasis and headings off, bullets kept as "•". */
    public static String prose(String reply) {
        StringBuilder out = new StringBuilder();
        for (String raw : reply.split("\n")) {
            String line = raw.strip().replace("**", "").replace("__", "");
            line = line.replaceAll("^#+\\s*", "");
            line = line.replaceAll("^[-*]\\s+", "\u2022 ");
            if (out.isEmpty() && line.isEmpty()) continue;
            out.append(line).append('\n');
        }
        return out.toString().strip().replaceAll("\n{3,}", "\n\n");
    }

    /** One line, its dressing off. */
    static String clean(String raw) {
        String line = raw.strip();
        line = line.replace("**", "").replace("__", "");
        line = NUMBERING.matcher(line).replaceFirst("");
        line = LINE_LABEL.matcher(line).replaceFirst("");
        line = SELF_NOTE.matcher(line).replaceAll("");
        if (line.startsWith("*") && line.endsWith("*") && line.length() > 2) line = line.substring(1, line.length() - 1);
        return unquote(line.strip());
    }

    private static String unquote(String line) {
        if (line.length() >= 2) {
            char a = line.charAt(0), b = line.charAt(line.length() - 1);
            if ((a == '"' && b == '"') || (a == '\u201C' && b == '\u201D') || (a == '\'' && b == '\'')) {
                return line.substring(1, line.length() - 1).strip();
            }
        }
        return line;
    }

    static boolean isChatter(String line) {
        return CHATTER.matcher(line).matches() || (line.endsWith(":") && line.split(" ").length <= 6);
    }

    /** "[Chorus]", "Chorus:", "(Verse 2)". */
    static boolean isLabel(String line) {
        String l = line.toLowerCase(Locale.ROOT).replaceAll("[\\[\\]():]", "").strip();
        return l.matches("(verse|chorus|bridge|pre-chorus|outro|intro|refrain|hook)( \\d+)?.{0,20}")
                && line.length() <= 30 && (line.startsWith("[") || line.startsWith("(") || line.endsWith(":") || l.split(" ").length <= 2);
    }

    /** "[Chorus]" for "Chorus:" or "(chorus)". */
    static String normalLabel(String line) {
        String inner = line.replaceAll("[\\[\\]():]", "").strip();
        return "[" + Character.toUpperCase(inner.charAt(0)) + inner.substring(1) + "]";
    }
}
