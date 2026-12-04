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

import net.cdahmedeh.poetwrite.pronunciation.Pronunciation.Source;

import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * Works out how any word is pronounced.
 *
 * In order, stopping at the first that works:
 * <ol>
 *   <li>The dictionary (CMU plus PoetWrite's corrections), as typed.</li>
 *   <li>Without surrounding quote marks.</li>
 *   <li>Possessives: "psyche's" is "psyche" plus -s.</li>
 *   <li>Dropped g: "lovin'" is "loving" ending in N instead of NG.</li>
 *   <li>Poetic elision: "glitt'ring" is "glittering" minus a syllable.</li>
 *   <li>Built from dictionary pieces ({@link Decomposer}).</li>
 *   <li>Guessed by the neural model ({@link NeuralG2p}).</li>
 * </ol>
 * Hyphenated words are pronounced part by part. "belovèd", with a grave
 * accent, gets its -ed sounded as a syllable, as poets intend.
 *
 * Thread-safe. Results are cached.
 */
public final class Pronouncer {

    private final CmuDictionary dictionary;
    private final Decomposer decomposer;
    private final NeuralG2p neural;
    private final Map<String, Pronunciation> cache = new ConcurrentHashMap<>();
    private volatile Map<String, List<String>> homophones;

    public Pronouncer(CmuDictionary dictionary, NeuralG2p neural) {
        this.dictionary = dictionary;
        this.decomposer = new Decomposer(dictionary);
        this.neural = neural;
    }

    /**
     * Other words pronounced exactly like this one, stress aside: "knight"
     * for "night". Words of letters only, from the dictionary. The first
     * call builds an index, which takes a few hundred milliseconds; call
     * off the UI thread.
     */
    public List<String> homophones(String word) {
        Pronunciation pronunciation = pronounce(word);
        if (pronunciation == null) return List.of();
        String key = soundKey(pronunciation.phonemes());
        String self = word.toLowerCase();
        return homophoneIndex().getOrDefault(key, List.of()).stream().filter(w -> !w.equals(self)).toList();
    }

    /** Every dictionary word and its pronunciation, for searches by sound. */
    public void forEachKnown(BiConsumer<String, List<String>> action) {
        dictionary.forEach((word, phonemes) -> action.accept(word, List.of(phonemes)));
    }

    private Map<String, List<String>> homophoneIndex() {
        Map<String, List<String>> index = homophones;
        if (index != null) return index;
        Map<String, List<String>> all = new HashMap<>(200_000);
        dictionary.forEach((word, phonemes) -> {
            if (word.chars().allMatch(c -> c >= 'a' && c <= 'z')) {
                all.computeIfAbsent(soundKey(List.of(phonemes)), k -> new ArrayList<>(2)).add(word);
            }
        });
        // Words with no homophone stay in: an unknown spelling can still
        // sound like one ("luv" like "love"), for spelling suggestions.
        Map<String, List<String>> complete = new HashMap<>(all.size());
        all.forEach((key, words) -> complete.put(key, List.copyOf(words)));
        homophones = complete;
        return complete;
    }

    private static String soundKey(List<String> phonemes) {
        StringBuilder key = new StringBuilder();
        for (String p : phonemes) key.append(Phonemes.base(p)).append(' ');
        return key.toString();
    }

    /** Loads the dictionary and the model. Takes about half a second. Call off the UI thread. */
    public static Pronouncer load() throws IOException {
        return new Pronouncer(CmuDictionary.load(), NeuralG2p.load());
    }

    /**
     * The pronunciation of a word as it appears in a poem, or null if it
     * has no letters.
     */
    public Pronunciation pronounce(String word) {
        String key = word.toLowerCase().replace('’', '\'');
        if (key.isEmpty()) return null;
        return cache.computeIfAbsent(key, this::compute);
    }

    private Pronunciation compute(String word) {
        boolean soundedEd = word.endsWith("èd");                // belovèd
        String plain = stripAccents(word).replace('‐', '-').replace('‑', '-');

        List<String> phonemes = new ArrayList<>();
        Source source = Source.DICTIONARY;
        for (String part : plain.split("-")) {
            Pronunciation p = single(part);
            if (p == null) continue;
            phonemes.addAll(p.phonemes());
            if (p.source().ordinal() > source.ordinal()) source = p.source();
        }
        if (phonemes.isEmpty()) return null;

        if (soundedEd) {
            phonemes = soundEd(phonemes);
            source = Source.DERIVED;
        }
        return new Pronunciation(phonemes, source);
    }

    /** One word with no hyphens. */
    private Pronunciation single(String word) {
        if (word.chars().noneMatch(Character::isLetter)) return null;

        String[] found = dictionary.get(word);
        if (found != null) return Pronunciation.of(found, Source.DICTIONARY);

        // Before the quote-trimming below, which would turn "lovin'" into the surname Lovin.
        if (word.endsWith("in'") && word.length() > 3) {
            String[] full = decomposer.known(word.substring(0, word.length() - 1) + "g");
            if (full != null && full[full.length - 1].equals("NG")) {
                String[] dropped = full.clone();
                dropped[dropped.length - 1] = "N";
                return derived(dropped);
            }
        }

        // 'twas keeps its apostrophe for the lookup above; "'hello'" loses its quotes here.
        String trimmed = trimApostrophes(word);
        if (!trimmed.equals(word)) {
            found = dictionary.get(trimmed);
            if (found != null) return Pronunciation.of(found, Source.DICTIONARY);
        }

        if (trimmed.endsWith("'s") && trimmed.length() > 2) {
            Pronunciation stem = single(trimmed.substring(0, trimmed.length() - 2));
            if (stem != null) return derived(Decomposer.plural(stem.phonemes().toArray(String[]::new)));
        }

        String letters = trimmed.replace("'", "").replaceAll("[^a-z]", "");
        if (letters.isEmpty()) return null;

        // Elision: the apostrophe stands for a dropped "e". Put it back to find
        // the full word ("glitt'ring" -> "glittering"), then drop that syllable.
        int apostrophe = trimmed.indexOf('\'');
        if (apostrophe > 0) {
            String restored = (trimmed.substring(0, apostrophe) + "e" + trimmed.substring(apostrophe + 1))
                    .replace("'", "");
            String[] full = decomposer.decompose(restored);
            if (full != null) return derived(elide(Arrays.asList(full)));
        }

        String[] built = decomposer.decompose(letters);
        if (built != null) {
            boolean exact = dictionary.contains(letters);
            return Pronunciation.of(built, exact ? Source.DICTIONARY : Source.DERIVED);
        }

        return Pronunciation.of(neural.predict(letters), Source.PREDICTED);
    }

    /**
     * Drops the unstressed vowel an apostrophe stands for: "heav'n" loses the
     * vowel after the stress, "flow'r" turns ER into R. Leaves at least one
     * syllable.
     */
    static List<String> elide(List<String> phonemes) {
        if (Phonemes.syllables(phonemes.toArray(String[]::new)) < 2) return phonemes;

        int stressed = -1;
        for (int i = 0; i < phonemes.size(); i++) {
            if (Phonemes.stress(phonemes.get(i)) > 0) { stressed = i; break; }
        }
        for (int i = stressed + 1; i < phonemes.size(); i++) {
            String p = phonemes.get(i);
            if (Phonemes.isVowel(p) && Phonemes.stress(p) == 0) {
                List<String> result = new ArrayList<>(phonemes);
                if (Phonemes.base(p).equals("ER")) result.set(i, "R");
                else result.remove(i);
                return result;
            }
        }
        return phonemes;
    }

    /** "-ed" sounded as its own syllable: belov-ed. */
    private static List<String> soundEd(List<String> phonemes) {
        int last = phonemes.size() - 1;
        String end = phonemes.get(last);
        if ((end.equals("D") || end.equals("T")) && last > 0 && !Phonemes.isVowel(phonemes.get(last - 1))) {
            List<String> result = new ArrayList<>(phonemes.subList(0, last));
            result.add("IH0");
            result.add("D");
            return result;
        }
        return phonemes;
    }

    private static Pronunciation derived(String[] phonemes) {
        return Pronunciation.of(phonemes, Source.DERIVED);
    }

    private static Pronunciation derived(List<String> phonemes) {
        return new Pronunciation(phonemes, Source.DERIVED);
    }

    private static String trimApostrophes(String word) {
        int start = 0, end = word.length();
        while (start < end && word.charAt(start) == '\'') start++;
        while (end > start && word.charAt(end - 1) == '\'') end--;
        return word.substring(start, end);
    }

    private static String stripAccents(String word) {
        return Normalizer.normalize(word, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    /** For tests: the phonemes of a word as one string. */
    String phonemesOf(String word) {
        Pronunciation p = pronounce(word);
        return p == null ? "" : String.join(" ", p.phonemes());
    }

    static String[] split(String phonemes) {
        return Arrays.stream(phonemes.split(" ")).filter(s -> !s.isEmpty()).toArray(String[]::new);
    }
}
