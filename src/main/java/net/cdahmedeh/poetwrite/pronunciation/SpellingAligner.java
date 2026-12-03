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

package net.cdahmedeh.poetwrite.pronunciation;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Works out which letters spell which sounds: in "powerlessness", the final
 * N AH S is spelled "ness", and the AH S before it "ess". This is how the
 * editor knows exactly which letters of a rhyme to underline.
 *
 * Dictionaries give a word's sounds but not this mapping, so it's found by
 * dynamic programming: the cheapest way to walk through the letters and the
 * sounds together, using a table of known spellings for each sound (EY can
 * be "a", "ai", "ay", "eigh"...), letters that can be silent (the e in
 * "time", the gh in "night"), and a costly fallback so any word aligns.
 *
 * Works on letters only; apostrophes, hyphens and accents in the word are
 * skipped, and the result points back into the word as typed.
 */
public final class SpellingAligner {
    private SpellingAligner() {}

    private static final double KNOWN = 0;           // a spelling from the table
    private static final double PAIR = 0.1;          // one spelling, two sounds: x = K S
    private static final double SOUND_ONLY = 2.5;    // a sound with no letters: the schwa in "rhythm"
    private static final double FALLBACK_VOWEL = 1.5;
    private static final double FALLBACK = 3;

    private static final int MAX_SPELLING = 4;

    // Known spellings of each sound. The letter strings are matched in the
    // word; the longest that fits is not always the best, so all are tried.
    // A leading ^ means only at the start of a word: "kn" is N in "knight"
    // but not in "blackness".
    private static final Map<String, List<String>> SPELLINGS = table(
            "AA a o ah aa al au ea ow e",
            "AE a ai au ae al",
            "AH u o a e i y ou oo oe io ia ai ei eo ea ua iou",
            "AO o a aw au ou oa augh ough al oo awe",
            "AW ou ow ough au",
            "AY i y igh ie ai ei ye uy eye eigh is aye",
            "EH e ea ai a ie ue ei eo u ae ay",
            "ER er ir ur or ear our ar yr re err urr ere irr eur ure r",
            "EY a ai ay ei eigh ey ea ae au e et ee aigh",
            "IH i y e ie ee ea ui a o u ei",
            "IY e ee ea ie ei y i ey eo ae oe ay",
            "OW o oa ow oe ough ew au eau oo ou owe oh",
            "OY oi oy uoy",
            "UH oo u ou o oul",
            "UW oo u ew ue ui o ou oe ough wo eu ieu",
            "B b bb", "CH ch tch t c ti cz", "D d dd ed", "DH th the",
            "F f ff ph gh", "G g gg gh gu gue", "HH h wh j",
            "JH j g dg dge gg d di ge gi dj",
            "K k c ck ch q cc kh cq que", "L l ll le lle", "M m mm mb mn lm me",
            "N n nn ^kn ^gn ^pn ne", "NG ng n ngue", "P p pp", "R r rr ^wr ^rh re",
            "S s ss c sc ce se ^ps st", "SH sh ti ci ss s ch si sci ce ssi sch",
            "T t tt ed th pt te", "TH th", "V v f ve vv ph", "W w wh u",
            "Y y i j", "Z z zz s ss x se ze", "ZH s si g z ge");

    // One spelling for two sounds.
    private static final List<String[]> PAIRS = List.of(
            new String[]{"x", "K", "S"}, new String[]{"x", "G", "Z"}, new String[]{"x", "K", "SH"},
            new String[]{"u", "Y", "UW"}, new String[]{"u", "Y", "UH"}, new String[]{"u", "Y", "AH"},
            new String[]{"ue", "Y", "UW"}, new String[]{"ew", "Y", "UW"}, new String[]{"eu", "Y", "UW"},
            new String[]{"iew", "Y", "UW"}, new String[]{"eau", "Y", "UW"}, new String[]{"you", "Y", "UW"},
            new String[]{"qu", "K", "W"}, new String[]{"o", "W", "AH"}, new String[]{"le", "AH", "L"},
            new String[]{"tz", "T", "S"}, new String[]{"ire", "AY", "ER"}, new String[]{"our", "AW", "ER"});

    // Letters (and "gh") that can be silent, with how unusual that is.
    private static final Map<String, Double> SILENT = Map.ofEntries(
            Map.entry("e", 0.4), Map.entry("gh", 0.5), Map.entry("h", 0.6), Map.entry("u", 0.8),
            Map.entry("w", 0.8), Map.entry("k", 0.8), Map.entry("b", 0.8), Map.entry("l", 0.9),
            Map.entry("t", 1.0), Map.entry("s", 1.0), Map.entry("p", 1.0), Map.entry("n", 1.0),
            Map.entry("g", 1.0), Map.entry("c", 1.0), Map.entry("d", 1.0), Map.entry("a", 1.0),
            Map.entry("i", 1.0), Map.entry("o", 1.0), Map.entry("y", 1.0));
    private static final double SILENT_FINAL_E = 0.2;
    private static final double SILENT_OTHER = 2;

    /**
     * Where in the word each sound's spelling starts.
     *
     * @return for each phoneme, the index in {@code word} of its first
     *         letter. A sound with no letters of its own (the schwa in
     *         "rhythm") points at the next letter.
     */
    public static int[] align(String word, List<String> phonemes) {
        // Letters only, lowercase, accents removed, remembering where each came from.
        StringBuilder letters = new StringBuilder();
        List<Integer> origin = new ArrayList<>();
        for (int i = 0; i < word.length(); i++) {
            String plain = Normalizer.normalize(String.valueOf(word.charAt(i)), Normalizer.Form.NFD);
            char c = Character.toLowerCase(plain.charAt(0));
            if (c >= 'a' && c <= 'z') {
                letters.append(c);
                origin.add(i);
            }
        }
        int n = letters.length();
        int m = phonemes.size();
        String[] sounds = phonemes.stream().map(Phonemes::base).toArray(String[]::new);

        double[][] cost = new double[n + 1][m + 1];
        int[][] fromI = new int[n + 1][m + 1];
        int[][] fromJ = new int[n + 1][m + 1];
        for (double[] row : cost) java.util.Arrays.fill(row, Double.MAX_VALUE);
        cost[0][0] = 0;

        for (int i = 0; i <= n; i++) {
            for (int j = 0; j <= m; j++) {
                double here = cost[i][j];
                if (here == Double.MAX_VALUE) continue;

                // Silent letters.
                for (int len = 1; len <= 2 && i + len <= n; len++) {
                    String chunk = letters.substring(i, i + len);
                    Double silent = SILENT.get(chunk);
                    if (silent == null) {
                        if (len > 1) continue;
                        silent = SILENT_OTHER;
                    }
                    if (chunk.equals("e") && i + 1 == n) silent = SILENT_FINAL_E;
                    relax(cost, fromI, fromJ, i, j, i + len, j, here + silent);
                }

                if (j == m) continue;

                // A sound with no letters.
                relax(cost, fromI, fromJ, i, j, i, j + 1, here + SOUND_ONLY);

                // Known spellings, doubled consonants, and pairs.
                for (int len = 1; len <= MAX_SPELLING && i + len <= n; len++) {
                    String chunk = letters.substring(i, i + len);
                    if (spells(chunk, sounds[j], i)) {
                        relax(cost, fromI, fromJ, i, j, i + len, j + 1, here + KNOWN);
                    }
                    if (j + 1 < m) {
                        for (String[] pair : PAIRS) {
                            if (pair[0].equals(chunk) && pair[1].equals(sounds[j]) && pair[2].equals(sounds[j + 1])) {
                                relax(cost, fromI, fromJ, i, j, i + len, j + 2, here + PAIR);
                            }
                        }
                    }
                }

                // Anything else, at a price.
                if (i < n) {
                    boolean bothVowels = "aeiouy".indexOf(letters.charAt(i)) >= 0 && Phonemes.isVowel(sounds[j]);
                    relax(cost, fromI, fromJ, i, j, i + 1, j + 1, here + (bothVowels ? FALLBACK_VOWEL : FALLBACK));
                }
            }
        }

        // Walk back from the end, noting where each sound starts.
        int[] starts = new int[m];
        int i = n, j = m;
        while (i > 0 || j > 0) {
            int pi = fromI[i][j], pj = fromJ[i][j];
            for (int k = pj; k < j; k++) {
                starts[k] = pi < n ? origin.get(pi) : word.length();
            }
            i = pi;
            j = pj;
        }
        return starts;
    }

    /**
     * Where the spelling of a word's sounds from {@code phoneme} onward
     * starts: the index in {@code word} of the first letter.
     */
    public static int letterStart(String word, List<String> phonemes, int phoneme) {
        if (phoneme <= 0) return firstLetter(word);
        if (phoneme >= phonemes.size()) return word.length();
        return align(word, phonemes)[phoneme];
    }

    private static boolean spells(String chunk, String sound, int position) {
        List<String> known = SPELLINGS.get(sound);
        if (known != null && known.contains(chunk)) return true;
        if (position == 0 && known != null && known.contains("^" + chunk)) return true;
        // Any doubled consonant spells what the single one does: "tt", "ss".
        return chunk.length() == 2 && chunk.charAt(0) == chunk.charAt(1)
                && "aeiou".indexOf(chunk.charAt(0)) < 0
                && known != null && known.contains(chunk.substring(1));
    }

    private static void relax(double[][] cost, int[][] fromI, int[][] fromJ,
                              int i, int j, int ni, int nj, double value) {
        if (value < cost[ni][nj]) {
            cost[ni][nj] = value;
            fromI[ni][nj] = i;
            fromJ[ni][nj] = j;
        }
    }

    private static int firstLetter(String word) {
        for (int i = 0; i < word.length(); i++) {
            if (Character.isLetter(word.charAt(i))) return i;
        }
        return 0;
    }

    private static Map<String, List<String>> table(String... rows) {
        Map<String, List<String>> table = new HashMap<>();
        for (String row : rows) {
            String[] parts = row.split(" ");
            table.put(parts[0], List.of(parts).subList(1, parts.length));
        }
        return table;
    }
}
