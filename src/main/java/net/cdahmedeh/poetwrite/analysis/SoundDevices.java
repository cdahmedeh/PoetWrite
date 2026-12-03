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

import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.WordAnalysis;
import net.cdahmedeh.poetwrite.pronunciation.Phonemes;
import net.cdahmedeh.poetwrite.pronunciation.SpellingAligner;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sound patterns inside a line:
 * <ul>
 *   <li><b>Alliteration:</b> two or more words starting with the same
 *       consonant sound. "The <u>c</u>ity <u>s</u>leeps" (s).</li>
 *   <li><b>Assonance:</b> three or more words whose stressed vowel is the
 *       same. "<u>sleeps</u> be<u>neath</u> ... <u>streets</u>" (ee). Two
 *       share a vowel too often by chance to count.</li>
 *   <li><b>Internal rhyme:</b> words in the line that rhyme fully, at least
 *       one of them before the end. "The <u>rain</u> again" (ain).</li>
 * </ul>
 * Only words that carry meaning count: "the", "and", "my" are left out (see
 * {@link FunctionWords}), and so is a word repeated as itself.
 */
public final class SoundDevices {
    private SoundDevices() {}

    public enum Device { ALLITERATION, ASSONANCE, INTERNAL_RHYME }

    /**
     * One sound pattern.
     *
     * @param device which kind
     * @param sound  the shared sound, spelled simply: "s", "ee", "-ain"
     * @param words  the words sharing it, in order
     */
    public record Echo(Device device, String sound, List<String> words) {
        public Echo {
            words = List.copyOf(words);
        }
    }

    private static final int MIN_ALLITERATION = 2;
    private static final int MIN_ASSONANCE = 3;

    // Sounds spelled as readers know them.
    private static final Map<String, String> VOWELS = Map.ofEntries(
            Map.entry("AA", "ah"), Map.entry("AE", "a"), Map.entry("AH", "uh"), Map.entry("AO", "aw"),
            Map.entry("AW", "ow"), Map.entry("AY", "eye"), Map.entry("EH", "eh"), Map.entry("ER", "ur"),
            Map.entry("EY", "ay"), Map.entry("IH", "ih"), Map.entry("IY", "ee"), Map.entry("OW", "oh"),
            Map.entry("OY", "oy"), Map.entry("UH", "uu"), Map.entry("UW", "oo"));
    private static final Map<String, String> CONSONANTS = Map.ofEntries(
            Map.entry("CH", "ch"), Map.entry("DH", "th"), Map.entry("TH", "th"), Map.entry("JH", "j"),
            Map.entry("NG", "ng"), Map.entry("SH", "sh"), Map.entry("ZH", "zh"), Map.entry("HH", "h"),
            Map.entry("Y", "y"), Map.entry("K", "k"), Map.entry("G", "g"));

    /** The line's sound patterns: alliteration, then assonance, then internal rhymes. */
    public static List<Echo> find(List<WordAnalysis> words) {
        List<WordAnalysis> content = new ArrayList<>();
        for (WordAnalysis word : words) {
            if (!word.phonemes().isEmpty() && !FunctionWords.contains(word.text())) content.add(word);
        }
        List<Echo> echoes = new ArrayList<>();

        Map<String, List<String>> starts = new LinkedHashMap<>();
        for (WordAnalysis word : content) {
            String first = word.phonemes().get(0);
            if (Phonemes.isVowel(first)) continue;
            addOnce(starts.computeIfAbsent(Phonemes.base(first), k -> new ArrayList<>()), word.text());
        }
        starts.forEach((sound, group) -> {
            if (group.size() >= MIN_ALLITERATION) echoes.add(new Echo(Device.ALLITERATION, consonant(sound), group));
        });

        Map<String, List<String>> vowels = new LinkedHashMap<>();
        for (WordAnalysis word : content) {
            int tail = RhymeMatcher.tailStart(word.phonemes());
            if (tail < 0) continue;
            addOnce(vowels.computeIfAbsent(Phonemes.base(word.phonemes().get(tail)), k -> new ArrayList<>()), word.text());
        }
        vowels.forEach((sound, group) -> {
            if (group.size() >= MIN_ASSONANCE) echoes.add(new Echo(Device.ASSONANCE, VOWELS.getOrDefault(sound, sound.toLowerCase()), group));
        });

        // Internal rhyme: groups of words rhyming fully, not all at the end.
        List<List<WordAnalysis>> rhymes = new ArrayList<>();
        for (WordAnalysis word : content) {
            boolean placed = false;
            for (List<WordAnalysis> group : rhymes) {
                WordAnalysis first = group.get(0);
                if (!first.text().equalsIgnoreCase(word.text())
                        && RhymeMatcher.compare(first.phonemes(), word.phonemes()).kind() == RhymeMatcher.Kind.FULL) {
                    group.add(word);
                    placed = true;
                    break;
                }
            }
            if (!placed) rhymes.add(new ArrayList<>(List.of(word)));
        }
        for (List<WordAnalysis> group : rhymes) {
            if (group.size() < 2) continue;
            WordAnalysis first = group.get(0);
            int letter = SpellingAligner.letterStart(first.text(), first.phonemes(), RhymeMatcher.tailStart(first.phonemes()));
            List<String> texts = new ArrayList<>();
            for (WordAnalysis word : group) addOnce(texts, word.text());
            if (texts.size() >= 2) echoes.add(new Echo(Device.INTERNAL_RHYME, "-" + first.text().substring(letter).toLowerCase(), texts));
        }
        return echoes;
    }

    private static String consonant(String phoneme) {
        return CONSONANTS.getOrDefault(phoneme, phoneme.toLowerCase());
    }

    /** Adds a word unless the same word, in any case, is already there: a repeat isn't an echo. */
    private static void addOnce(List<String> group, String word) {
        for (String w : group) {
            if (w.equalsIgnoreCase(word)) return;
        }
        group.add(word);
    }
}
