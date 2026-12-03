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

import net.cdahmedeh.poetwrite.pronunciation.Phonemes;

import java.util.List;
import java.util.Map;

/**
 * Decides whether two words rhyme, how, and which of their sounds rhyme.
 *
 * Everything is measured on the word's ending: its phonemes from the last
 * stressed vowel onward. "reflections" ends in EH K SH AH N Z, "day" in EY.
 *
 * <b>Full rhyme</b> ({@link Kind#FULL}): the endings are identical.
 * day / way, unforgettable / regrettable.
 *
 * <b>Slant rhymes</b>, when any of these hold:
 * <ul>
 *   <li>{@link Kind#VOWEL} (assonance): the same vowels throughout the
 *       ending. For a one-syllable ending that's all: night / life, know /
 *       home, dream / seems. Longer endings also need similar consonants:
 *       darkness / harshness, but not morning / orange. rummy / numbness
 *       don't count, as their second vowels differ.</li>
 *   <li>{@link Kind#CONSONANTS} (consonance): different stressed vowel,
 *       identical sounds after it. love / move, unforgettable / depletable.</li>
 *   <li>{@link Kind#ENDING}: the last syllables are unstressed and share
 *       their vowel and what follows. powerlessness / vastness ("-ness"),
 *       soulless / powerlessness ("-ess"). When the consonant before that
 *       vowel differs, plain grammatical endings (-ing, -ed, -es) don't
 *       count, or every verb would rhyme with every other.</li>
 * </ul>
 *
 * Each result also says where the shared sounds start in each word, which
 * is what gets underlined: the whole ending for full rhymes and vowel
 * rhymes, which are alike throughout, and only the identical final sounds
 * for the other two. So powerlessness shares "ness" with vastness but only
 * "ess" with soulless.
 *
 * Stress digits are ignored when comparing sounds, and so is a quirk of
 * CMU's spelling of vowels before R (see {@link #BEFORE_R}).
 */
public final class RhymeMatcher {
    private RhymeMatcher() {}

    public enum Kind {
        NONE, FULL, VOWEL, CONSONANTS, ENDING;

        public boolean isSlant() {
            return this != NONE && this != FULL;
        }
    }

    /**
     * How two words rhyme.
     *
     * @param startA index of the first shared phoneme in the first word
     * @param startB the same in the second word
     */
    public record Rhyme(Kind kind, int startA, int startB) {
        static final Rhyme NONE = new Rhyme(Kind.NONE, -1, -1);

        /** The same rhyme seen from the other word. */
        public Rhyme reversed() {
            return new Rhyme(kind, startB, startA);
        }
    }

    // How similar the sounds after the stressed vowel must be, overall, for
    // assonance on endings of two or more syllables. Lets darkness /
    // harshness through, keeps morning / orange (0.5) out.
    private static final double ASSONANCE_THRESHOLD = 0.52;

    // Cost of a sound present in one ending but not the other.
    private static final double GAP_COST = 0.5;

    private enum Manner { STOP, FRICATIVE, AFFRICATE, NASAL, LIQUID, GLIDE }

    private static final Map<String, Manner> MANNERS = Map.ofEntries(
            Map.entry("P", Manner.STOP), Map.entry("B", Manner.STOP), Map.entry("T", Manner.STOP),
            Map.entry("D", Manner.STOP), Map.entry("K", Manner.STOP), Map.entry("G", Manner.STOP),
            Map.entry("F", Manner.FRICATIVE), Map.entry("V", Manner.FRICATIVE), Map.entry("TH", Manner.FRICATIVE),
            Map.entry("DH", Manner.FRICATIVE), Map.entry("S", Manner.FRICATIVE), Map.entry("Z", Manner.FRICATIVE),
            Map.entry("SH", Manner.FRICATIVE), Map.entry("ZH", Manner.FRICATIVE), Map.entry("HH", Manner.FRICATIVE),
            Map.entry("CH", Manner.AFFRICATE), Map.entry("JH", Manner.AFFRICATE),
            Map.entry("M", Manner.NASAL), Map.entry("N", Manner.NASAL), Map.entry("NG", Manner.NASAL),
            Map.entry("L", Manner.LIQUID), Map.entry("R", Manner.LIQUID),
            Map.entry("W", Manner.GLIDE), Map.entry("Y", Manner.GLIDE));

    // Pairs that differ only in voicing: cut / cud.
    private static final Map<String, String> VOICING_PAIRS = Map.of(
            "P", "B", "T", "D", "K", "G", "F", "V", "TH", "DH", "S", "Z", "SH", "ZH", "CH", "JH");

    // CMU writes the same vowel two ways before R: "here" HH IY R but "near"
    // N IH R. These are treated as one sound when followed by R.
    private static final Map<String, String> BEFORE_R = Map.of(
            "IY", "IH", "EY", "EH", "OW", "AO", "UW", "UH");

    // -ing, -ed, -es: shared by too many words to count as a rhyme on their own.
    private static final List<List<String>> GRAMMATICAL_ENDINGS = List.of(
            List.of("IH", "NG"), List.of("IH", "D"), List.of("AH", "D"),
            List.of("IH", "Z"), List.of("AH", "Z"));

    public static Rhyme compare(List<String> original, List<String> other) {
        List<String> a = normalize(original);
        List<String> b = normalize(other);
        int tailA = tailStart(a);
        int tailB = tailStart(b);
        if (tailA < 0 || tailB < 0) return Rhyme.NONE;

        List<String> endA = a.subList(tailA, a.size());
        List<String> endB = b.subList(tailB, b.size());

        if (sameSounds(endA, endB)) return new Rhyme(Kind.FULL, tailA, tailB);

        List<String> afterA = endA.subList(1, endA.size());
        List<String> afterB = endB.subList(1, endB.size());
        boolean sameVowel = Phonemes.base(endA.get(0)).equals(Phonemes.base(endB.get(0)));

        // One syllable: the shared vowel is enough (night / life, know / home).
        // Longer endings also need similar consonants, or "morning" would
        // rhyme with "orange".
        if (sameVowels(endA, endB)
                && (vowels(endA) == 1 || similarity(afterA, afterB) >= ASSONANCE_THRESHOLD)) {
            return new Rhyme(Kind.VOWEL, tailA, tailB);
        }
        if (!sameVowel && sameSounds(afterA, afterB) && hasConsonant(afterA)) {
            return new Rhyme(Kind.CONSONANTS, tailA + 1, tailB + 1);
        }
        if (endingsMatch(a, b)) {
            int shared = commonSuffix(a, b);
            return new Rhyme(Kind.ENDING,
                    Math.max(tailA, a.size() - shared), Math.max(tailB, b.size() - shared));
        }
        return Rhyme.NONE;
    }

    /**
     * Applies {@link #BEFORE_R}, keeping stress digits.
     */
    static List<String> normalize(List<String> phonemes) {
        List<String> result = new java.util.ArrayList<>(phonemes);
        for (int i = 0; i + 1 < result.size(); i++) {
            String p = result.get(i);
            String merged = BEFORE_R.get(Phonemes.base(p));
            if (merged != null && Phonemes.base(result.get(i + 1)).equals("R")) {
                result.set(i, merged + p.charAt(p.length() - 1));
            }
        }
        return result;
    }

    /**
     * Where the rhyming part of a word starts: its last vowel with primary
     * or secondary stress, or its last vowel if none is stressed. -1 if the
     * word has no vowel.
     */
    static int tailStart(List<String> phonemes) {
        int lastVowel = -1;
        for (int i = phonemes.size() - 1; i >= 0; i--) {
            String p = phonemes.get(i);
            if (!Phonemes.isVowel(p)) continue;
            if (lastVowel < 0) lastVowel = i;
            if (Phonemes.stress(p) > 0) return i;
        }
        return lastVowel;
    }

    /**
     * Both words end in an unstressed syllable with the same vowel and the
     * same sounds after it: -ness, -tions, -able. If the consonant before
     * the vowel matches too, that's enough. If it doesn't, the shared part
     * needs a consonant after the vowel and mustn't be just -ing, -ed or -es.
     */
    private static boolean endingsMatch(List<String> a, List<String> b) {
        int vowelA = lastVowel(a);
        int vowelB = lastVowel(b);
        if (vowelA < 1 || vowelB < 1) return false;
        if (Phonemes.stress(a.get(vowelA)) != 0 || Phonemes.stress(b.get(vowelB)) != 0) return false;
        if (vowels(a) < 2 || vowels(b) < 2) return false;

        List<String> restA = a.subList(vowelA, a.size());
        List<String> restB = b.subList(vowelB, b.size());
        if (!sameSounds(restA, restB)) return false;

        String onsetA = a.get(vowelA - 1);
        String onsetB = b.get(vowelB - 1);
        boolean sameOnset = !Phonemes.isVowel(onsetA)
                && Phonemes.base(onsetA).equals(Phonemes.base(onsetB));
        if (sameOnset) return true;

        List<String> shared = restA.stream().map(Phonemes::base).toList();
        return restA.size() > 1 && !GRAMMATICAL_ENDINGS.contains(shared);
    }

    /** How many phonemes the two words share at the end. */
    private static int commonSuffix(List<String> a, List<String> b) {
        int n = 0;
        while (n < a.size() && n < b.size()
                && Phonemes.base(a.get(a.size() - 1 - n)).equals(Phonemes.base(b.get(b.size() - 1 - n)))) {
            n++;
        }
        return n;
    }

    /**
     * How alike two sound sequences are, from 0 to 1: 1 minus their edit
     * distance over the longer length, where swapping similar consonants
     * costs less than swapping different ones.
     */
    static double similarity(List<String> a, List<String> b) {
        int n = a.size(), m = b.size();
        if (n == 0 && m == 0) return 1;

        double[][] cost = new double[n + 1][m + 1];
        for (int i = 1; i <= n; i++) cost[i][0] = i * GAP_COST;
        for (int j = 1; j <= m; j++) cost[0][j] = j * GAP_COST;
        for (int i = 1; i <= n; i++) {
            for (int j = 1; j <= m; j++) {
                double swap = cost[i - 1][j - 1] + (1 - soundSimilarity(a.get(i - 1), b.get(j - 1)));
                double gap = Math.min(cost[i - 1][j], cost[i][j - 1]) + GAP_COST;
                cost[i][j] = Math.min(swap, gap);
            }
        }
        return 1 - cost[n][m] / Math.max(n, m);
    }

    /**
     * 1 for the same sound, 0.8 for consonants differing only in voicing
     * (T / D), 0.6 for the same kind of consonant (M / N), 0.3 for two
     * different vowels, 0 otherwise.
     */
    public static double soundSimilarity(String a, String b) {
        String x = Phonemes.base(a), y = Phonemes.base(b);
        if (x.equals(y)) return 1;
        boolean vowelX = Phonemes.isVowel(x), vowelY = Phonemes.isVowel(y);
        if (vowelX && vowelY) return 0.3;
        if (vowelX || vowelY) return 0;
        if (y.equals(VOICING_PAIRS.get(x)) || x.equals(VOICING_PAIRS.get(y))) return 0.8;
        Manner mx = MANNERS.get(x), my = MANNERS.get(y);
        return mx != null && mx == my ? 0.6 : 0;
    }

    private static boolean sameSounds(List<String> a, List<String> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            if (!Phonemes.base(a.get(i)).equals(Phonemes.base(b.get(i)))) return false;
        }
        return true;
    }

    private static boolean hasConsonant(List<String> phonemes) {
        return phonemes.stream().anyMatch(p -> !Phonemes.isVowel(p));
    }

    /**
     * The same vowels in the same order. Unstressed AH and IH both stand for
     * a schwa in CMU ("-ness" is N AH S or N IH S), so they count as one.
     */
    private static boolean sameVowels(List<String> a, List<String> b) {
        List<String> va = a.stream().filter(Phonemes::isVowel).toList();
        List<String> vb = b.stream().filter(Phonemes::isVowel).toList();
        if (va.size() != vb.size()) return false;
        for (int i = 0; i < va.size(); i++) {
            if (!vowelKey(va.get(i)).equals(vowelKey(vb.get(i)))) return false;
        }
        return true;
    }

    private static String vowelKey(String vowel) {
        String base = Phonemes.base(vowel);
        return Phonemes.stress(vowel) == 0 && base.equals("IH") ? "AH" : base;
    }

    private static int vowels(List<String> phonemes) {
        return (int) phonemes.stream().filter(Phonemes::isVowel).count();
    }

    private static int lastVowel(List<String> phonemes) {
        for (int i = phonemes.size() - 1; i >= 0; i--) {
            if (Phonemes.isVowel(phonemes.get(i))) return i;
        }
        return -1;
    }
}
