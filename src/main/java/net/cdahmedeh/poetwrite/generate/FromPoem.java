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


package net.cdahmedeh.poetwrite.generate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * New lines made only from a poem's own words, three old techniques:
 * <ul>
 *   <li><b>Markov:</b> lines that walk the poem's word pairs. Each next
 *       word is one that followed the last two somewhere in the poem, so it
 *       sounds like the poem while saying something new.</li>
 *   <li><b>Cut-up:</b> the poem's phrases, cut at punctuation and before
 *       "and", "in", "beneath"..., and pasted together from different lines
 *       (Tzara, Burroughs).</li>
 *   <li><b>Erasure:</b> words picked out of the poem in order, the rest
 *       blacked out, so they still read as a sentence: a determiner, an
 *       adjective, a noun, a verb...</li>
 * </ul>
 * Lines the poem already has, or that only copy a stretch of one line, are
 * left out.
 */
public final class FromPoem {
    private FromPoem() {}

    public enum Kind {
        MARKOV("in its voice", "new lines that follow the poem's own word pairs"),
        CUT_UP("cut-up", "phrases of different lines pasted together"),
        ERASURE("erasure", "words picked out of the poem in order, the rest blacked out");

        public final String label;
        public final String description;

        Kind(String label, String description) {
            this.label = label;
            this.description = description;
        }
    }

    /** A word of the poem, with its part of speech (lowercase Penn Treebank) or null. */
    public record Word(String text, String tag) {}

    // How much of a poem each needs.
    private static final int MARKOV_WORDS = 25;
    private static final int CUT_UP_FRAGMENTS = 4;
    private static final int ERASURE_WORDS = 20;
    private static final int MAX_WORDS = 12;
    private static final int ATTEMPTS_PER_RESULT = 25;
    // An erasure looks this far ahead for its next word.
    private static final int ERASURE_REACH = 30;

    private static final Set<String> CUT_BEFORE = Set.of(
            "and", "but", "or", "yet", "in", "into", "beneath", "under", "over", "through", "across", "against",
            "toward", "towards", "beyond", "behind", "with", "without", "while", "when", "until", "like", "as", "of");

    // Erasure sentence shapes: each slot lists the tags that may fill it.
    private static final String[][][] SHAPES = {
            {{"dt", "prp$"}, {"jj"}, {"nn", "nns"}},
            {{"dt", "prp$"}, {"nn", "nns"}, {"vbz", "vbd", "vbp", "vb"}, {"in"}, {"dt", "prp$"}, {"nn", "nns"}},
            {{"jj"}, {"nns"}, {"vbp", "vbd"}},
            {{"prp"}, {"vbd", "vbp", "vbz"}, {"dt", "prp$"}, {"jj"}, {"nn", "nns"}},
            {{"nn", "nns"}, {"in"}, {"nn", "nns"}},
            {{"dt"}, {"nn"}, {"vbz", "vbd"}, {"rb", "jj"}},
            {{"vb"}, {"dt", "prp$"}, {"nn", "nns"}},
            {{"prp"}, {"vbd", "vbp", "vbz"}, {"in"}, {"dt", "prp$"}, {"jj"}, {"nn", "nns"}},
    };

    /** Whether the poem has enough words for a kind. */
    public static boolean enough(Kind kind, List<List<Word>> lines) {
        return switch (kind) {
            case MARKOV -> count(lines) >= MARKOV_WORDS;
            case CUT_UP -> fragments(lines).size() >= CUT_UP_FRAGMENTS;
            case ERASURE -> count(lines) >= ERASURE_WORDS;
        };
    }

    /** Up to {@code count} different new lines. */
    public static List<String> make(Kind kind, List<List<Word>> poem, Random random, int count) {
        // A line's first word is capitalised only for starting the line:
        // inside a new one, it shouldn't be ("I" stays).
        List<List<Word>> lines = new ArrayList<>();
        for (List<Word> line : poem) {
            List<Word> words = new ArrayList<>(line);
            if (!words.isEmpty()) {
                Word first = words.get(0);
                String text = first.text();
                boolean onlyFirstCapital = text.length() > 1 && Character.isUpperCase(text.charAt(0))
                        && text.substring(1).equals(text.substring(1).toLowerCase(Locale.ROOT));
                boolean name = first.tag() != null && first.tag().startsWith("nnp");
                if (!name && (onlyFirstCapital || text.length() == 1 && !text.equals("I") && !text.equals("O"))) {
                    words.set(0, new Word(text.toLowerCase(Locale.ROOT), first.tag()));
                }
            }
            lines.add(words);
        }
        Set<String> existing = new java.util.HashSet<>();
        for (List<Word> line : lines) existing.add(join(line).toLowerCase(Locale.ROOT));
        Set<String> results = new LinkedHashSet<>();
        Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < count * ATTEMPTS_PER_RESULT && results.size() < count; i++) {
            String line = switch (kind) {
                case MARKOV -> markov(lines, random);
                case CUT_UP -> cutUp(lines, random);
                case ERASURE -> erasure(lines, random);
            };
            if (line == null) continue;
            String lower = line.toLowerCase(Locale.ROOT);
            if (existing.contains(lower) || copiesALine(lower, existing) || !seen.add(lower)) continue;
            results.add(capitalise(line));
        }
        return new ArrayList<>(results);
    }

    // -------------------------------------------------------------------------
    // Markov

    private static final String START = "\u0002", END = "\u0003";

    private static String markov(List<List<Word>> lines, Random random) {
        Map<String, List<String>> pairs = new HashMap<>();
        Map<String, List<String>> singles = new HashMap<>();
        List<String> starts = new ArrayList<>();
        for (List<Word> line : lines) {
            if (line.isEmpty()) continue;
            List<String> words = new ArrayList<>();
            words.add(START);
            for (Word w : line) words.add(w.text());
            words.add(END);
            starts.add(words.get(1));
            for (int i = 0; i + 1 < words.size(); i++) {
                singles.computeIfAbsent(key(words.get(i)), k -> new ArrayList<>()).add(words.get(i + 1));
                if (i + 2 < words.size()) {
                    pairs.computeIfAbsent(key(words.get(i)) + " " + key(words.get(i + 1)), k -> new ArrayList<>()).add(words.get(i + 2));
                }
            }
        }
        if (starts.isEmpty()) return null;
        List<String> out = new ArrayList<>();
        String previous = START;
        String current = starts.get(random.nextInt(starts.size()));
        out.add(current);
        while (out.size() < MAX_WORDS) {
            List<String> next = pairs.get(key(previous) + " " + key(current));
            // Few pairs to go on: fall back to what followed the last word alone, now and then.
            if (next == null || (next.size() == 1 && random.nextInt(3) == 0)) {
                List<String> single = singles.get(key(current));
                if (single != null) next = single;
            }
            if (next == null) break;
            String word = next.get(random.nextInt(next.size()));
            if (word.equals(END)) break;
            out.add(word);
            previous = current;
            current = word;
        }
        return out.size() < 3 ? null : String.join(" ", out);
    }

    private static String key(String word) {
        return word.toLowerCase(Locale.ROOT);
    }

    // -------------------------------------------------------------------------
    // Cut-up

    private record Fragment(int line, List<String> words) {}

    private static List<Fragment> fragments(List<List<Word>> lines) {
        List<Fragment> fragments = new ArrayList<>();
        for (int n = 0; n < lines.size(); n++) {
            List<String> current = new ArrayList<>();
            for (Word w : lines.get(n)) {
                if (CUT_BEFORE.contains(w.text().toLowerCase(Locale.ROOT)) && current.size() >= 2) {
                    fragments.add(new Fragment(n, current));
                    current = new ArrayList<>();
                }
                current.add(w.text());
            }
            if (current.size() >= 2) fragments.add(new Fragment(n, current));
        }
        return fragments;
    }

    private static String cutUp(List<List<Word>> lines, Random random) {
        List<Fragment> fragments = fragments(lines);
        if (fragments.size() < 2) return null;
        int pieces = random.nextInt(4) == 0 ? 3 : 2;
        List<String> out = new ArrayList<>();
        Set<Integer> fromLines = new java.util.HashSet<>();
        for (int i = 0; i < pieces * 4 && fromLines.size() < pieces; i++) {
            Fragment f = fragments.get(random.nextInt(fragments.size()));
            if (!fromLines.add(f.line())) continue;
            out.addAll(f.words());
        }
        if (fromLines.size() < 2 || out.size() > MAX_WORDS + 2) return null;
        return String.join(" ", out);
    }

    // -------------------------------------------------------------------------
    // Erasure

    private static String erasure(List<List<Word>> lines, Random random) {
        List<Word> stream = new ArrayList<>();
        for (List<Word> line : lines) stream.addAll(line);
        if (stream.isEmpty()) return null;
        String[][] shape = SHAPES[random.nextInt(SHAPES.length)];
        int at = random.nextInt(Math.max(1, stream.size() / 2));
        List<String> out = new ArrayList<>();
        for (String[] slot : shape) {
            List<Integer> matches = new ArrayList<>();
            for (int i = at; i < Math.min(stream.size(), at + ERASURE_REACH); i++) {
                if (stream.get(i).tag() != null && List.of(slot).contains(stream.get(i).tag())) matches.add(i);
                if (matches.size() >= 3) break;
            }
            if (matches.isEmpty()) return null;
            int pick = matches.get(random.nextInt(matches.size()));
            out.add(stream.get(pick).text());
            at = pick + 1;
        }
        return String.join(" ", out);
    }

    // -------------------------------------------------------------------------

    private static boolean copiesALine(String line, Set<String> existing) {
        for (String original : existing) if (original.contains(line)) return true;
        return false;
    }

    private static int count(List<List<Word>> lines) {
        int n = 0;
        for (List<Word> line : lines) n += line.size();
        return n;
    }

    private static String join(List<Word> line) {
        List<String> words = new ArrayList<>();
        for (Word w : line) words.add(w.text());
        return String.join(" ", words);
    }

    private static String capitalise(String line) {
        return Character.toUpperCase(line.charAt(0)) + line.substring(1);
    }
}
