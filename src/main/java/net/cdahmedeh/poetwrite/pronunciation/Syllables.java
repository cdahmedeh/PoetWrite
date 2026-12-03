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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Splits a pronunciation into syllables, and shows them two ways: as
 * written syllables of the word ("pet·ri·fied") and as a readable
 * respelling ("PET-ruh-fyde").
 *
 * Where a syllable ends:
 * <ul>
 *   <li>Each vowel sound is one syllable.</li>
 *   <li>Consonants between two vowels go to the second syllable, as many
 *       as English allows a syllable to start with: "pe-tri", since words
 *       can start with "tr", but "Il-se", not "I-lse".</li>
 *   <li>Except after a stressed short vowel, which takes one consonant
 *       back: "PET-ri", not "PE-tri". English syllables don't end on a
 *       stressed short vowel.</li>
 *   <li>Clusters starting with S ("st", "sn") only start a syllable inside
 *       a word when that syllable is stressed: "mi-STAKE", but "EKS-truh"
 *       and "con-scious-ness".</li>
 * </ul>
 */
public final class Syllables {
    private Syllables() {}

    // Consonant clusters an English syllable can start with.
    private static final Set<String> ONSETS = Set.of(
            "P R", "P L", "B R", "B L", "T R", "D R", "K R", "K L", "G R", "G L",
            "F R", "F L", "TH R", "SH R", "S P", "S T", "S K", "S M", "S N", "S L", "S W",
            "T W", "D W", "K W", "G W", "TH W", "P Y", "B Y", "F Y", "V Y", "K Y", "M Y", "HH Y",
            "S P R", "S P L", "S T R", "S K R", "S K W", "S P Y", "S K Y", "S K L");

    // Short vowels, which can't end a stressed syllable.
    private static final Set<String> SHORT_VOWELS = Set.of("AE", "EH", "IH", "AH", "UH", "AA");

    // Respelling of each vowel: in a syllable ending with it, then in one
    // closed by a consonant.
    private static final Map<String, String[]> VOWEL_SPELLINGS = Map.ofEntries(
            Map.entry("AA", new String[]{"ah", "ah"}), Map.entry("AE", new String[]{"a", "a"}),
            Map.entry("AH", new String[]{"uh", "u"}), Map.entry("AO", new String[]{"aw", "aw"}),
            Map.entry("AW", new String[]{"ow", "ow"}), Map.entry("AY", new String[]{"y", "y"}),
            Map.entry("EH", new String[]{"eh", "e"}), Map.entry("ER", new String[]{"ur", "ur"}),
            Map.entry("EY", new String[]{"ay", "ay"}), Map.entry("IH", new String[]{"ih", "i"}),
            Map.entry("IY", new String[]{"ee", "ee"}), Map.entry("OW", new String[]{"oh", "oh"}),
            Map.entry("OY", new String[]{"oy", "oy"}), Map.entry("UH", new String[]{"uu", "uu"}),
            Map.entry("UW", new String[]{"oo", "oo"}));

    private static final Map<String, String> CONSONANT_SPELLINGS = Map.ofEntries(
            Map.entry("CH", "ch"), Map.entry("DH", "dh"), Map.entry("TH", "th"), Map.entry("JH", "j"),
            Map.entry("NG", "ng"), Map.entry("SH", "sh"), Map.entry("ZH", "zh"), Map.entry("HH", "h"));

    /**
     * The phonemes grouped by syllable. A word with no vowel sound comes
     * back as one group.
     */
    public static List<List<String>> split(List<String> phonemes) {
        List<Integer> vowels = new ArrayList<>();
        for (int i = 0; i < phonemes.size(); i++) {
            if (Phonemes.isVowel(phonemes.get(i))) vowels.add(i);
        }
        if (vowels.size() < 2) return List.of(List.copyOf(phonemes));

        // Where each syllable after the first starts.
        List<Integer> starts = new ArrayList<>();
        for (int v = 1; v < vowels.size(); v++) {
            int previous = vowels.get(v - 1);
            int vowel = vowels.get(v);

            // The longest legal onset among the consonants in between.
            boolean stressedNext = Phonemes.stress(phonemes.get(vowel)) > 0;
            int start = vowel;
            while (start - 1 > previous && isOnset(phonemes.subList(start - 1, vowel), stressedNext)) start--;

            // A stressed short vowel keeps one consonant.
            String before = phonemes.get(previous);
            boolean stressedShort = Phonemes.stress(before) == 1 && SHORT_VOWELS.contains(Phonemes.base(before));
            if (stressedShort && start == previous + 1 && start < vowel) start++;

            starts.add(start);
        }

        List<List<String>> syllables = new ArrayList<>();
        int from = 0;
        for (int start : starts) {
            syllables.add(List.copyOf(phonemes.subList(from, start)));
            from = start;
        }
        syllables.add(List.copyOf(phonemes.subList(from, phonemes.size())));
        return syllables;
    }

    /**
     * The word cut into its written syllables, following the sounds:
     * "petrified" becomes pet, ri, fied. Silent letters stay with the
     * syllable before them. Two spelling adjustments, as dictionaries do:
     * a doubled consonant splits down the middle ("rab-bit", "hor-ri-fied"),
     * and a sound spelled with a trailing vowel letter moves whole to the
     * next syllable ("am-bi-tions", not "am-biti-ons"). Characters that
     * aren't letters (an apostrophe) stay where they are.
     */
    public static List<String> written(String word, List<String> phonemes, List<List<String>> syllables) {
        if (syllables.size() < 2) return List.of(word);

        int[] starts = SpellingAligner.align(word, phonemes);
        List<Integer> cuts = new ArrayList<>();
        int phoneme = 0;
        for (int s = 0; s < syllables.size() - 1; s++) {
            phoneme += syllables.get(s).size();
            int cut = adjust(word, phonemes, starts, phoneme);
            int previous = cuts.isEmpty() ? 0 : cuts.get(cuts.size() - 1);
            cuts.add(Math.max(previous + 1, Math.min(cut, word.length() - 1)));
        }

        List<String> pieces = new ArrayList<>();
        int from = 0;
        for (int cut : cuts) {
            if (cut <= from || cut >= word.length()) continue;
            pieces.add(word.substring(from, cut));
            from = cut;
        }
        pieces.add(word.substring(from));
        return pieces;
    }

    // Sounds often spelled with a trailing vowel letter: ti, ci, si, ge, di.
    private static final Set<String> HUSHING = Set.of("SH", "ZH", "CH", "JH");

    /** Where to cut the word before the syllable starting at this phoneme. */
    private static int adjust(String word, List<String> phonemes, int[] starts, int phoneme) {
        int cut = starts[phoneme];
        int previousStart = phoneme > 0 ? starts[phoneme - 1] : 0;

        // The sound before the cut is a hushing sound spelled with letters
        // ending in a vowel ("ti" in ambitions): move that spelling to the
        // next syllable.
        if (phoneme > 1 && HUSHING.contains(Phonemes.base(phonemes.get(phoneme - 1)))
                && cut - previousStart >= 2 && cut <= word.length()
                && isVowelLetter(word.charAt(cut - 1)) && !isVowelLetter(word.charAt(previousStart))
                && starts[phoneme - 2] < previousStart) {
            return previousStart;
        }
        // The cut falls after a doubled consonant: "rabb|it", "curr|ents".
        if (cut - 2 >= previousStart && isDoubledConsonant(word, cut - 2)) {
            return cut - 1;
        }
        // Or before one: "ho|rrified".
        int next = phoneme + 1 < starts.length ? starts[phoneme + 1] : word.length();
        if (next - cut == 2 && isDoubledConsonant(word, cut)) {
            return cut + 1;
        }
        return cut;
    }

    private static boolean isDoubledConsonant(String word, int at) {
        if (at < 0 || at + 1 >= word.length()) return false;
        char a = Character.toLowerCase(word.charAt(at)), b = Character.toLowerCase(word.charAt(at + 1));
        return a == b && Character.isLetter(a) && !isVowelLetter(a);
    }

    private static boolean isVowelLetter(char c) {
        return "aeiouy".indexOf(Character.toLowerCase(c)) >= 0;
    }

    /**
     * A readable respelling, syllables joined by hyphens, the stressed one
     * in capitals: "poem" is POH-uhm, "depletable" dih-PLEE-tuh-buhl,
     * "night" NYTE.
     */
    public static String respell(List<List<String>> syllables) {
        List<String> parts = new ArrayList<>();
        for (List<String> syllable : syllables) {
            StringBuilder part = new StringBuilder();
            boolean stressed = false;
            int vowel = -1;
            for (int i = 0; i < syllable.size(); i++) {
                if (Phonemes.isVowel(syllable.get(i))) { vowel = i; break; }
            }
            for (int i = 0; i < syllable.size(); i++) {
                String p = syllable.get(i);
                if (i == vowel) {
                    stressed = Phonemes.stress(p) == 1;
                    boolean closed = i < syllable.size() - 1;
                    String base = Phonemes.base(p);
                    if (base.equals("AY") && i == 0) {
                        part.append("eye");
                    } else {
                        String[] spellings = VOWEL_SPELLINGS.getOrDefault(base, new String[]{base.toLowerCase(), base.toLowerCase()});
                        part.append(Phonemes.stress(p) == 0 && base.equals("AH") ? "uh" : spellings[closed ? 1 : 0]);
                    }
                } else {
                    part.append(CONSONANT_SPELLINGS.getOrDefault(p, p.toLowerCase()));
                }
            }
            // A long "eye" sound closed by one consonant reads better with an
            // e after it: NYTE, not NYT. Not after clusters: MYNDZ.
            if (vowel >= 0 && vowel == syllable.size() - 2 && Phonemes.base(syllable.get(vowel)).equals("AY")) {
                part.append('e');
            }
            parts.add(stressed ? part.toString().toUpperCase() : part.toString());
        }
        return String.join("-", parts);
    }

    private static boolean isOnset(List<String> consonants, boolean stressed) {
        if (consonants.stream().anyMatch(Phonemes::isVowel)) return false;
        if (consonants.size() == 1) return !consonants.get(0).equals("NG");
        if (!stressed && consonants.get(0).equals("S")) return false;
        return ONSETS.contains(String.join(" ", consonants));
    }
}
