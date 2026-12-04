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
import java.util.List;
import java.util.Locale;

/**
 * What the model reads in a poem: the devices it finds, each placed on the
 * words it quotes, and its description of the whole.
 *
 * The model is asked for one finding per line, "device | quote | what it
 * does" ({@link Prompts#analyse}). Small models misquote: the quote is found
 * in the poem ignoring case, spacing and punctuation, and failing that, by
 * its longest run of words that is there. A finding whose words aren't in
 * the poem at all is dropped rather than put in the wrong place.
 *
 * These are readings, not facts (the roadmap's "possible metaphor", not
 * "this is a metaphor"), and the editor says so.
 */
public final class Reading {

    private Reading() {}

    /** Kinds of device, each drawn its own way in the editor. */
    public enum Category { COMPARISON, PERSON, IMAGERY, SYMBOL, CONTRAST, EMPHASIS, SOUND, TURN, OTHER }

    /**
     * One device the model found.
     *
     * @param device as it named it, "metaphor", "imagery (sound)"
     * @param quote  the words it quoted
     * @param says   what it says the device does
     */
    public record Finding(String device, Category category, String quote, String says) {}

    /** A finding placed in a text: from {@code start} to {@code end}. */
    public record Spot(Finding finding, int start, int end) {}

    // A quote found by a run of its words needs at least this many.
    private static final int MIN_RUN = 3;

    /**
     * The findings in a reply. While it's still being written, the last line
     * may be cut off, so only lines ended by a newline count.
     */
    public static List<Finding> parse(String reply, boolean finished) {
        List<Finding> out = new ArrayList<>();
        if (reply == null) return out;
        String[] lines = reply.split("\n", -1);
        int complete = finished ? lines.length : lines.length - 1;
        for (int i = 0; i < complete; i++) {
            String line = lines[i].strip().replaceAll("^[-*\\d.)\\s]+", "");
            String[] parts = line.split("\\|");
            if (parts.length < 3) continue;
            String device = parts[0].strip().replaceAll("[*_`]", "").toLowerCase(Locale.ROOT);
            String quote = parts[1].strip().replaceAll("^[\"“'‘]+|[\"”'’]+$", "").strip();
            String says = String.join("|", java.util.Arrays.copyOfRange(parts, 2, parts.length)).strip();
            if (device.isEmpty() || quote.isEmpty() || device.equals("device")) continue;
            out.add(new Finding(device, category(device), quote, says));
        }
        return out;
    }

    public static Category category(String device) {
        String d = device.toLowerCase(Locale.ROOT);
        if (has(d, "metaphor", "simile", "analogy", "conceit", "comparison")) return Category.COMPARISON;
        if (has(d, "personif", "apostrophe", "anthropomorph", "pathetic", "address")) return Category.PERSON;
        if (has(d, "imagery", "image", "sensory")) return Category.IMAGERY;
        if (has(d, "symbol", "motif", "allusion", "metonym", "synecdoche", "archetype")) return Category.SYMBOL;
        if (has(d, "paradox", "oxymoron", "contrast", "antithesis", "juxtapos", "irony", "ironic")) return Category.CONTRAST;
        if (has(d, "hyperbole", "exaggerat", "understatement", "litotes", "meiosis")) return Category.EMPHASIS;
        if (has(d, "repetition", "anaphora", "refrain", "epistrophe", "alliteration", "assonance", "consonance",
                "onomatopoeia", "rhyme", "parallel")) return Category.SOUND;
        if (has(d, "turn", "volta", "shift")) return Category.TURN;
        return Category.OTHER;
    }

    private static boolean has(String text, String... parts) {
        for (String p : parts) if (text.contains(p)) return true;
        return false;
    }

    /** Places findings in a text, dropping the ones whose words aren't in it. */
    public static List<Spot> place(String text, List<Finding> findings) {
        List<Spot> out = new ArrayList<>();
        for (Finding f : findings) {
            int[] at = locate(text, f.quote());
            if (at != null) out.add(new Spot(f, at[0], at[1]));
        }
        return out;
    }

    /**
     * Where a quote is in a text, ignoring case, spacing and punctuation,
     * whole words only; else its longest run of at least three words that
     * is. Null if neither is there.
     */
    public static int[] locate(String text, String quote) {
        Normal t = normal(text);
        String q = normal(quote).text.strip();
        if (q.isEmpty()) return null;
        int[] exact = find(t, q);
        if (exact != null) return exact;
        String[] words = q.split(" ");
        for (int size = words.length - 1; size >= MIN_RUN; size--) {
            for (int from = 0; from + size <= words.length; from++) {
                int[] run = find(t, String.join(" ", java.util.Arrays.copyOfRange(words, from, from + size)));
                if (run != null) return run;
            }
        }
        return null;
    }

    /** A text in lower case with every run of non-word characters made one space, and where each character came from. */
    private record Normal(String text, int[] from) {}

    private static Normal normal(String text) {
        StringBuilder out = new StringBuilder();
        int[] from = new int[text.length() + 1];
        boolean space = true;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean word = Character.isLetterOrDigit(c) || c == '\'' || c == '’';
            if (word) {
                from[out.length()] = i;
                out.append(c == '’' ? '\'' : Character.toLowerCase(c));
                space = false;
            } else if (!space) {
                from[out.length()] = i;
                out.append(' ');
                space = true;
            }
        }
        return new Normal(out.toString(), from);
    }

    private static int[] find(Normal t, String q) {
        for (int at = t.text.indexOf(q); at >= 0; at = t.text.indexOf(q, at + 1)) {
            int end = at + q.length();
            boolean startsWord = at == 0 || t.text.charAt(at - 1) == ' ';
            boolean endsWord = end == t.text.length() || t.text.charAt(end) == ' ';
            if (startsWord && endsWord) return new int[]{t.from[at], t.from[end - 1] + 1};
        }
        return null;
    }

    // -------------------------------------------------------------------------
    // The poem as a whole

    // The lines of an explanation, in order.
    private static final List<String> ASPECTS = List.of("subject", "themes", "tone", "mood", "sentiment", "movement");

    /**
     * The lines of the model's description of a poem: "Subject: ...",
     * "Themes: ...", each once, in order, without anything around them.
     * While it's being written, the last line may be part of one.
     */
    public static List<String> explanation(String reply) {
        List<String> out = new ArrayList<>();
        if (reply == null) return out;
        for (String raw : reply.split("\n")) {
            String line = raw.strip().replaceAll("^[-*\\s]+", "").replace("**", "");
            int colon = line.indexOf(':');
            if (colon <= 0) continue;
            String aspect = line.substring(0, colon).strip().toLowerCase(Locale.ROOT);
            if (!ASPECTS.contains(aspect)) continue;
            String said = line.substring(colon + 1).strip();
            if (said.isEmpty()) continue;
            out.add(Character.toUpperCase(aspect.charAt(0)) + aspect.substring(1) + ": " + said);
        }
        return out;
    }
}
