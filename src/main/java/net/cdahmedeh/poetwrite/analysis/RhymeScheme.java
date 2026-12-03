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

package net.cdahmedeh.poetwrite.analysis;

import net.cdahmedeh.poetwrite.analysis.RhymeMatcher.Kind;
import net.cdahmedeh.poetwrite.analysis.RhymeMatcher.Rhyme;
import net.cdahmedeh.poetwrite.pronunciation.Phonemes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Groups line endings that rhyme and gives each group a letter.
 *
 * Lines are taken in order. Each joins the group it rhymes with best,
 * compared against every line already in that group:
 * <ul>
 *   <li>Full rhymes join across the whole poem, so a chorus can rhyme with
 *       the first verse.</li>
 *   <li>Slant rhymes only join within the same stanza. Across a whole
 *       poem, too many words share a vowel or an "-ness".</li>
 *   <li>A full match beats a slant one. Between equals, the group used
 *       most recently wins.</li>
 * </ul>
 *
 * Where a line rhymes: a full rhyme from its last stressed vowel. A slant
 * rhyme on the sounds it has in common with the rest of its group, so a
 * group reads as one ending: darkness, harshness, blackness all rhyme on
 * "ness", though darkness and blackness alone share "kness". When the lines
 * disagree, the longest ending shared with at least half of them wins:
 * soulless, powerlessness, vastness give "ess", "ness", "ness".
 *
 * A group of one isn't a rhyme and gets no letter. Letters go A, B, C...
 * in order of first appearance with no gaps, then AA, AB after Z.
 *
 * Then each line picks its best partner in the group: one in its own
 * stanza if it has any, and among those a full rhyme first, otherwise the
 * one sharing the most sounds, otherwise the nearest. That partner decides how the line is described
 * (full, or which kind of slant) and which of its sounds rhyme. Except: a
 * slant rhyme whose group only shares an unstressed ending is described as
 * that, so darkness, harshness, consciousness and blackness are all
 * "same unstressed ending", though darkness and harshness also share a vowel.
 */
public final class RhymeScheme {
    private RhymeScheme() {}

    /** A line that can rhyme: where it is and how its last word sounds. */
    public record Ending(int line, int stanza, List<String> phonemes) {}

    /**
     * A line's place in the scheme.
     *
     * @param letter   the group's letter
     * @param kind     how it rhymes with its best partner, or with its group (see above)
     * @param start    index of its first rhyming phoneme
     * @param partners line indexes of the rest of its group, in order
     */
    public record Placement(String letter, Kind kind, int start, List<Integer> partners) {}

    /** Lines that rhyme together, and the last line that joined. */
    private static final class Group {
        final List<Ending> members = new ArrayList<>();
        int lastLine;
    }

    /** The placement of each line that rhymes, by line index. */
    public static Map<Integer, Placement> assign(List<Ending> endings) {
        List<Group> groups = new ArrayList<>();

        for (Ending ending : endings) {
            Group bestGroup = null;
            int bestStrength = 0;

            for (Group group : groups) {
                int strength = 0;
                for (Ending member : group.members) {
                    strength = Math.max(strength, strength(rhyme(ending, member)));
                }
                if (strength == 0) continue;
                if (strength > bestStrength || (strength == bestStrength && group.lastLine > bestGroup.lastLine)) {
                    bestGroup = group;
                    bestStrength = strength;
                }
            }

            if (bestGroup == null) {
                bestGroup = new Group();
                groups.add(bestGroup);
            }
            bestGroup.members.add(ending);
            bestGroup.lastLine = ending.line();
        }

        Map<Integer, Placement> result = new HashMap<>();
        int letters = 0;
        for (Group group : groups) {
            if (group.members.size() < 2) continue;
            String letter = letterFor(letters++);
            for (Ending ending : group.members) {
                result.put(ending.line(), place(ending, group, letter));
            }
        }
        return result;
    }

    private static Placement place(Ending ending, Group group, String letter) {
        Rhyme best = null;
        int bestDistance = Integer.MAX_VALUE;
        List<Integer> partners = new ArrayList<>();

        for (Ending other : group.members) {
            if (other != ending) partners.add(other.line());
        }

        // Partners in the same stanza first: "love" there is described by
        // the "comes" it slant-rhymes with, not by an exact "above" verses
        // away. Only a line with no partner in its stanza looks further.
        for (boolean sameStanza : new boolean[] {true, false}) {
            for (Ending other : group.members) {
                if (other == ending || (sameStanza && other.stanza() != ending.stanza())) continue;
                Rhyme rhyme = rhyme(ending, other);
                if (rhyme.kind() == Kind.NONE) continue;
                int distance = Math.abs(other.line() - ending.line());
                if (best == null || better(rhyme, distance, best, bestDistance, ending)) {
                    best = rhyme;
                    bestDistance = distance;
                }
            }
            if (best != null) break;
        }

        // Every member rhymes with at least one other (that's how it joined),
        // but stay safe: describe it as a slant rhyme on its ending.
        if (best == null) {
            return new Placement(letter, Kind.ENDING, RhymeMatcher.tailStart(ending.phonemes()), partners);
        }
        int start = best.startA();
        Kind kind = best.kind();
        if (kind.isSlant()) {
            int shared = sharedWithGroup(ending, group);
            if (shared > 0) {
                start = shared;
                // What the group shares is an unstressed ending, whatever
                // this line's closest partner has in common with it.
                if (shared > RhymeMatcher.tailStart(ending.phonemes())) kind = Kind.ENDING;
            }
        }
        return new Placement(letter, kind, start, partners);
    }

    /**
     * Where the ending this line shares with at least half the other lines
     * of its group in the same stanza starts: the same sounds, stress aside.
     *
     * @return the index of its first phoneme, or -1 if that ending has no vowel
     */
    private static int sharedWithGroup(Ending ending, Group group) {
        List<Integer> lengths = new ArrayList<>();
        for (Ending other : group.members) {
            if (other != ending && other.stanza() == ending.stanza()) {
                lengths.add(sameEnding(ending.phonemes(), other.phonemes()));
            }
        }
        if (lengths.isEmpty()) return -1;
        lengths.sort(null);
        // The longest length at least half the others reach.
        int length = lengths.get(lengths.size() - (lengths.size() + 1) / 2);

        List<String> phonemes = ending.phonemes();
        int start = phonemes.size() - length;
        for (int i = start; i < phonemes.size(); i++) {
            if (Phonemes.isVowel(phonemes.get(i))) return start;
        }
        return -1;
    }

    /** How many sounds two pronunciations end with in common, stress aside. */
    private static int sameEnding(List<String> a, List<String> b) {
        int n = 0;
        while (n < a.size() && n < b.size()
                && Phonemes.base(a.get(a.size() - 1 - n)).equals(Phonemes.base(b.get(b.size() - 1 - n)))) {
            n++;
        }
        return n;
    }

    private static boolean better(Rhyme rhyme, int distance, Rhyme best, int bestDistance, Ending ending) {
        boolean full = rhyme.kind() == Kind.FULL, bestFull = best.kind() == Kind.FULL;
        if (full != bestFull) return full;
        int shared = ending.phonemes().size() - rhyme.startA();
        int bestShared = ending.phonemes().size() - best.startA();
        if (shared != bestShared) return shared > bestShared;
        return distance < bestDistance;
    }

    /** How two endings rhyme, with slant rhymes limited to one stanza. */
    private static Rhyme rhyme(Ending a, Ending b) {
        Rhyme rhyme = RhymeMatcher.compare(a.phonemes(), b.phonemes());
        if (rhyme.kind().isSlant() && a.stanza() != b.stanza()) return Rhyme.NONE;
        return rhyme;
    }

    private static int strength(Rhyme rhyme) {
        return switch (rhyme.kind()) {
            case FULL -> 2;
            case NONE -> 0;
            default -> 1;
        };
    }

    /** 0 is A, 25 is Z, 26 is AA. */
    static String letterFor(int index) {
        StringBuilder letter = new StringBuilder();
        index++;
        while (index > 0) {
            index--;
            letter.insert(0, (char) ('A' + index % 26));
            index /= 26;
        }
        return letter.toString();
    }
}
