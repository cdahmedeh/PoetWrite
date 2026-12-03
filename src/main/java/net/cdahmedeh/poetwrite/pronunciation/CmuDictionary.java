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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * The CMU Pronouncing Dictionary (about 135,000 words), with PoetWrite's
 * own corrections from poetic.dict layered on top.
 *
 * Only the first pronunciation of each word is kept. CMU lists the most
 * common one first, which is what gets counted. See docs/decisions.md for
 * why words like "fire" and "every" are ambiguous.
 */
public final class CmuDictionary {
    private static final String CMU_RESOURCE = "/pronunciation/cmudict.dict";
    private static final String POETIC_RESOURCE = "/pronunciation/poetic.dict";

    private final Map<String, String[]> words;

    private CmuDictionary(Map<String, String[]> words) {
        this.words = words;
    }

    /** Takes a few hundred milliseconds. Call off the UI thread. */
    public static CmuDictionary load() throws IOException {
        Map<String, String[]> words = new HashMap<>(200_000);
        Map<String, String> phonemes = new HashMap<>();   // shares the ~70 phoneme strings
        read(CMU_RESOURCE, words, phonemes, false);
        read(POETIC_RESOURCE, words, phonemes, true);
        return new CmuDictionary(words);
    }

    /** Builds a dictionary from given entries. For tests. */
    static CmuDictionary of(Map<String, String[]> entries) {
        return new CmuDictionary(new HashMap<>(entries));
    }

    /** The pronunciation of a lowercase word, or null if CMU doesn't have it. */
    public String[] get(String word) {
        return words.get(word);
    }

    public boolean contains(String word) {
        return words.containsKey(word);
    }

    /** Every word and its pronunciation, in no particular order. */
    public void forEach(BiConsumer<String, String[]> action) {
        words.forEach(action);
    }

    private static void read(String resource, Map<String, String[]> words,
                             Map<String, String> phonemes, boolean override) throws IOException {
        InputStream stream = CmuDictionary.class.getResourceAsStream(resource);
        if (stream == null) {
            throw new IOException("Missing resource " + resource);
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int comment = line.indexOf('#');
                if (comment >= 0) line = line.substring(0, comment);
                line = line.strip();
                if (line.isEmpty()) continue;

                String[] parts = line.split("\\s+");
                String word = parts[0];

                // "read(2)" is a second pronunciation of "read". Skipped.
                if (word.endsWith(")")) continue;
                if (!override && words.containsKey(word)) continue;

                String[] phones = new String[parts.length - 1];
                for (int i = 1; i < parts.length; i++) {
                    phones[i - 1] = phonemes.computeIfAbsent(parts[i], p -> p);
                }
                words.put(word, phones);
            }
        }
    }
}
