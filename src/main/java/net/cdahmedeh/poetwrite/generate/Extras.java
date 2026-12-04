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

import net.cdahmedeh.poetwrite.generate.LineMaker.Line;
import net.cdahmedeh.poetwrite.generate.LineMaker.Target;
import net.cdahmedeh.poetwrite.generate.WordBank.Entry;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/** Titles, and acrostics: two generators that aren't single lines or stanzas. */
public final class Extras {
    private Extras() {}

    // Title patterns: N a singular noun, Ns a plural, J an adjective, V a verb.
    private static final String[] TITLES = {
            "The N of Ns", "Ns", "On Ns", "What the N Knew", "Elegy for the N", "A Short History of Ns",
            "In Praise of Ns", "The Last N", "J Ns", "After the N", "Small Ns", "How to V a N",
            "Self-Portrait as a N", "Letter to the N", "Still Life with N", "Ode to the N", "Song of the N",
            "Before the N", "N, N, N", "The J N", "Ns at Night", "Instructions for the N", "Notes on N",
            "Where the Ns Go", "A N Remembers"};
    private static final Set<String> SMALL = Set.of("of", "the", "a", "an", "to", "for", "with", "on", "in", "as", "at", "and");
    private static final int ATTEMPTS_PER_RESULT = 20;
    private static final int ACROSTIC_LINE_ATTEMPTS = 300;

    /** Up to {@code count} titles, from the vocabulary: give it the poem's words to title the poem. */
    public static List<String> titles(Vocabulary words, Random random, int count) {
        Set<String> results = new LinkedHashSet<>();
        for (int i = 0; i < count * ATTEMPTS_PER_RESULT && results.size() < count; i++) {
            String pattern = TITLES[random.nextInt(TITLES.length)];
            StringBuilder title = new StringBuilder();
            boolean failed = false;
            Set<String> used = new java.util.HashSet<>();
            for (String part : pattern.split(" ")) {
                String trailing = part.endsWith(",") ? "," : "";
                String bare = trailing.isEmpty() ? part : part.substring(0, part.length() - 1);
                String tag = switch (bare) {
                    case "N" -> "nn";
                    case "Ns" -> "nns";
                    case "J" -> "jj";
                    case "V" -> "vb";
                    default -> null;
                };
                String word = bare;
                if (tag != null) {
                    Entry e = words.draw(tag, random, x -> !used.contains(x.lemma()) && x.syllables() <= 3);
                    if (e == null) { failed = true; break; }
                    used.add(e.lemma());
                    word = e.word();
                }
                if (!title.isEmpty()) title.append(' ');
                title.append(word).append(trailing);
            }
            if (!failed) results.add(titleCase(fixArticles(title.toString())));
        }
        return new ArrayList<>(results);
    }

    /**
     * Acrostics: one line for each letter of a word, starting with it.
     * A letter no line can be found for ("x") gets a single word, or the
     * letter alone.
     */
    public static List<List<String>> acrostics(String word, LineMaker maker, Random random, int count) {
        List<List<String>> results = new ArrayList<>();
        String letters = word.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        if (letters.isEmpty()) return results;
        for (int n = 0; n < count; n++) {
            List<String> lines = new ArrayList<>();
            for (char letter : letters.toCharArray()) {
                Target target = Target.free().startingWith(letter);
                Line found = null;
                for (int i = 0; i < ACROSTIC_LINE_ATTEMPTS && found == null; i++) found = maker.attempt(target, random);
                if (found != null) {
                    lines.add(found.text());
                } else {
                    Entry e = maker.vocabulary().draw("nn", random, x -> x.word().charAt(0) == letter);
                    if (e == null) e = maker.vocabulary().draw("jj", random, x -> x.word().charAt(0) == letter);
                    lines.add(e == null ? String.valueOf(Character.toUpperCase(letter)) : LineMaker.capitalise(e.word()));
                }
            }
            results.add(lines);
        }
        return results;
    }

    private static String fixArticles(String title) {
        StringBuilder out = new StringBuilder();
        String[] words = title.split(" ");
        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            if (w.equals("a") && i + 1 < words.length && "aeiou".indexOf(Character.toLowerCase(words[i + 1].charAt(0))) >= 0) w = "an";
            if (!out.isEmpty()) out.append(' ');
            out.append(w);
        }
        return out.toString();
    }

    private static String titleCase(String title) {
        StringBuilder out = new StringBuilder();
        String[] words = title.split(" ");
        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            boolean small = i > 0 && SMALL.contains(w.toLowerCase(Locale.ROOT));
            if (!out.isEmpty()) out.append(' ');
            out.append(small ? w.toLowerCase(Locale.ROOT) : Character.toUpperCase(w.charAt(0)) + w.substring(1));
        }
        return out.toString();
    }
}
