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

import net.cdahmedeh.poetwrite.generate.LineGrammar.Mood;
import net.cdahmedeh.poetwrite.generate.LineGrammar.Tense;
import net.cdahmedeh.poetwrite.generate.LineMaker.Line;
import net.cdahmedeh.poetwrite.generate.LineMaker.Target;
import net.cdahmedeh.poetwrite.generate.WordBank.Entry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Writes stanzas in a form: each line's length, meter and rhyme letter.
 *
 * The first line of each rhyme letter is written freely, then kept only if
 * its last word has enough rhymes in the vocabulary for the lines still to
 * come; the later lines of the letter rhyme with it exactly, each with a
 * different word. A stanza whose line can't be found is started again.
 */
public final class Stanzas {
    private Stanzas() {}

    /**
     * One line of a form.
     *
     * @param syllables how many, or 0 for any
     * @param pattern   the stress pattern, "x/x/x/x/", or null for any
     * @param meterName what the line must scan as, or null to only follow the pattern
     * @param rhyme     its rhyme letter, or null for a line that needn't rhyme
     */
    public record LineSpec(int syllables, String pattern, String meterName, Character rhyme, Mood mood) {

        static LineSpec meter(String pattern, String name, Character rhyme) {
            return new LineSpec(pattern.length(), pattern, name, rhyme, Mood.ANY);
        }

        static LineSpec syllables(int syllables, Mood mood) {
            return new LineSpec(syllables, null, null, null, mood);
        }
    }

    private static final String TETRAMETER = "x/x/x/x/";
    private static final String TRIMETER = "x/x/x/";
    private static final String PENTAMETER = "x/x/x/x/x/";
    private static final String ANAPEST_LONG = "x/xx/xx/";
    private static final String ANAPEST_SHORT = "x/xx/";

    /** Stanza forms. */
    public enum Form {
        QUATRAIN("quatrain", "4 lines rhyming ABAB, iambic tetrameter", rhymed("ABAB", TETRAMETER, "iambic tetrameter")),
        COUPLETS("couplets", "4 lines rhyming AABB, iambic tetrameter", rhymed("AABB", TETRAMETER, "iambic tetrameter")),
        ENVELOPE("envelope", "4 lines rhyming ABBA, iambic tetrameter", rhymed("ABBA", TETRAMETER, "iambic tetrameter")),
        BALLAD("ballad", "4 lines rhyming ABCB, iambic, 8 6 8 6 syllables (common meter)", List.of(
                LineSpec.meter(TETRAMETER, "iambic tetrameter", 'A'),
                LineSpec.meter(TRIMETER, "iambic trimeter", 'B'),
                LineSpec.meter(TETRAMETER, "iambic tetrameter", 'C'),
                LineSpec.meter(TRIMETER, "iambic trimeter", 'B'))),
        HEROIC_COUPLET("heroic couplet", "2 lines rhyming AA, iambic pentameter", rhymed("AA", PENTAMETER, "iambic pentameter")),
        TERCET("tercet", "3 lines rhyming ABA, iambic tetrameter", rhymed("ABA", TETRAMETER, "iambic tetrameter")),
        LIMERICK("limerick", "5 lines rhyming AABBA, bouncing anapests", List.of(
                LineSpec.meter(ANAPEST_LONG, null, 'A'), LineSpec.meter(ANAPEST_LONG, null, 'A'),
                LineSpec.meter(ANAPEST_SHORT, null, 'B'), LineSpec.meter(ANAPEST_SHORT, null, 'B'),
                LineSpec.meter(ANAPEST_LONG, null, 'A'))),
        HAIKU("haiku", "3 unrhymed lines of 5, 7 and 5 syllables", List.of(
                LineSpec.syllables(5, Mood.IMAGE), LineSpec.syllables(7, Mood.ANY), LineSpec.syllables(5, Mood.IMAGE))),
        TANKA("tanka", "5 unrhymed lines of 5, 7, 5, 7 and 7 syllables", List.of(
                LineSpec.syllables(5, Mood.IMAGE), LineSpec.syllables(7, Mood.ANY), LineSpec.syllables(5, Mood.IMAGE),
                LineSpec.syllables(7, Mood.ANY), LineSpec.syllables(7, Mood.ANY))),
        CINQUAIN("cinquain", "5 unrhymed lines of 2, 4, 6, 8 and 2 syllables", List.of(
                LineSpec.syllables(2, Mood.SHORT), LineSpec.syllables(4, Mood.IMAGE), LineSpec.syllables(6, Mood.ANY),
                LineSpec.syllables(8, Mood.ANY), LineSpec.syllables(2, Mood.SHORT))),
        FREE("free verse", "4 unrhymed lines of any length", List.of(
                LineSpec.syllables(0, Mood.ANY), LineSpec.syllables(0, Mood.ANY),
                LineSpec.syllables(0, Mood.ANY), LineSpec.syllables(0, Mood.ANY)));

        public final String label;
        public final String description;
        public final List<LineSpec> lines;

        Form(String label, String description, List<LineSpec> lines) {
            this.label = label;
            this.description = description;
            this.lines = lines;
        }
    }

    /** A written stanza, with each line's rhyme letter (or null). */
    public record Stanza(List<Line> lines, List<Character> letters) {}

    private static final int LINE_ATTEMPTS = 250;
    private static final int STANZA_ATTEMPTS = 5;
    // A first line's last word needs this many rhymes per line still to rhyme with it.
    private static final int RHYMES_PER_LINE = 3;

    private static List<LineSpec> rhymed(String scheme, String pattern, String name) {
        List<LineSpec> lines = new ArrayList<>();
        for (char letter : scheme.toCharArray()) lines.add(LineSpec.meter(pattern, name, letter));
        return lines;
    }

    /** Up to {@code count} stanzas of these lines, fewer if they're hard to find. */
    public static List<Stanza> make(List<LineSpec> specs, LineMaker maker, Random random, int count) {
        List<Stanza> stanzas = new ArrayList<>();
        for (int i = 0; i < count * STANZA_ATTEMPTS && stanzas.size() < count; i++) {
            Stanza stanza = attempt(specs, maker, random);
            if (stanza != null) stanzas.add(stanza);
        }
        return stanzas;
    }

    private static Stanza attempt(List<LineSpec> specs, LineMaker maker, Random random) {
        Tense tense = random.nextInt(3) == 0 ? Tense.PAST : Tense.PRESENT;
        Map<Character, String> rhymes = new HashMap<>();
        Map<Character, Integer> still = new HashMap<>();
        for (LineSpec spec : specs) if (spec.rhyme() != null) still.merge(spec.rhyme(), 1, Integer::sum);
        Set<String> used = new HashSet<>();

        List<Line> lines = new ArrayList<>();
        List<Character> letters = new ArrayList<>();
        for (LineSpec spec : specs) {
            Target target = Target.free().mood(spec.mood()).tense(tense);
            if (spec.pattern() != null) target = target.meter(spec.pattern(), spec.meterName());
            else if (spec.syllables() > 0) target = target.syllables(spec.syllables());

            Character letter = spec.rhyme();
            String rhyme = letter == null ? null : rhymes.get(letter);
            if (rhyme != null) target = target.rhyme(rhyme, used);

            Line found = null;
            for (int i = 0; i < LINE_ATTEMPTS && found == null; i++) {
                Line line = maker.attempt(target, random);
                if (line == null || used.contains(line.endWord())) continue;
                // The first line of a letter: its last word needs rhymes to come.
                if (letter != null && rhyme == null && still.get(letter) > 1
                        && rhymesFor(line, maker) < (still.get(letter) - 1) * RHYMES_PER_LINE) continue;
                found = line;
            }
            if (found == null) return null;
            if (letter != null) {
                still.merge(letter, -1, Integer::sum);
                if (rhyme == null) {
                    String key = maker.rhymeOf(found.endWord());
                    if (key == null) return null;
                    rhymes.put(letter, key);
                }
            }
            used.add(found.endWord());
            lines.add(found);
            letters.add(letter);
        }
        return new Stanza(lines, letters);
    }

    /** How many other words in the usual vocabulary rhyme with a line's last word. */
    private static int rhymesFor(Line line, LineMaker maker) {
        String key = maker.rhymeOf(line.endWord());
        if (key == null) return 0;
        Set<String> lemmas = new HashSet<>();
        for (Entry e : maker.vocabulary().usual().rhymingWith(key)) {
            if (!e.word().equals(line.endWord())) lemmas.add(e.lemma());
        }
        return lemmas.size();
    }
}
