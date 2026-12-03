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
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PronouncerTest {

    /** Loaded once for all tests; takes about half a second. */
    static final Pronouncer PRONOUNCER = load();

    private static Pronouncer load() {
        try {
            return Pronouncer.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int syllables(String word) {
        return PRONOUNCER.pronounce(word).syllables();
    }

    private static Source source(String word) {
        return PRONOUNCER.pronounce(word).source();
    }

    @Test
    void dictionaryWords() {
        assertEquals("P OW1 AH0 M", PRONOUNCER.phonemesOf("poem"));
        assertEquals(5, syllables("unpredictable"));
        assertEquals(Source.DICTIONARY, source("Petrified"));
    }

    @Test
    void possessives() {
        assertEquals(2, syllables("psyche's"));
        assertEquals(3, syllables("trellis's"));   // after a hissing sound, -'s adds a syllable
        assertEquals("S AY1 K IY0 Z", PRONOUNCER.phonemesOf("psyche's"));
    }

    @Test
    void wordsBuiltFromPieces() {
        assertEquals(4, syllables("depletable"));
        assertEquals(Source.DERIVED, source("depletable"));
        assertEquals(2, syllables("fakeness"));
        assertEquals(2, syllables("pricetag"));
        assertEquals(4, syllables("reimagines"));
    }

    @Test
    void britishAndCanadianSpellings() {
        assertEquals("K AH1 L ER0", PRONOUNCER.phonemesOf("colour"));
        assertEquals(3, syllables("organised"));
        assertEquals(3, syllables("favourites"));
    }

    @Test
    void poeticForms() {
        assertEquals(1, syllables("heav'n"));
        assertEquals(1, syllables("o'er"));
        assertEquals(2, syllables("glitt'ring"));       // glittering minus a syllable
        assertEquals(1, syllables("fall'n"));
        assertEquals(1, syllables("'tis"));
        assertEquals("L AH1 V IH0 N", PRONOUNCER.phonemesOf("lovin'"));
        assertEquals(3, syllables("belovèd"));          // the grave accent sounds the -ed
        assertEquals(2, syllables("beloved"));
    }

    @Test
    void curlyApostrophesHyphensAndQuotes() {
        assertEquals(1, syllables("mind’s"));
        assertEquals(2, syllables("oh-oh"));
        assertEquals(2, syllables("'hello'"));
    }

    @Test
    void unknownWordsFallBackToTheNeuralModel() {
        assertEquals(Source.PREDICTED, source("blorptastic"));
        assertTrue(syllables("blorptastic") >= 3);
    }

    @Test
    void wordsWithoutLettersHaveNoPronunciation() {
        assertNull(PRONOUNCER.pronounce("--"));
        assertNull(PRONOUNCER.pronounce(""));
    }

    /**
     * 138 real words missing from CMU, with hand-checked syllable counts.
     * Measured at 95.7% when this was written; the three single-method
     * fallbacks (rules, neural, RiTa's letter-to-sound) each scored about
     * 90% alone. Fails if a change makes it noticeably worse.
     */
    @Test
    void unknownWordBenchmark() throws IOException {
        List<String> misses = new ArrayList<>();
        int total = 0;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                PronouncerTest.class.getResourceAsStream("/pronunciation/unknown-words.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] parts = line.split(" ");
                total++;
                int counted = syllables(parts[0]);
                if (counted != Integer.parseInt(parts[1])) misses.add(parts[0] + "=" + counted);
            }
        }
        double accuracy = 1 - (double) misses.size() / total;
        assertTrue(accuracy >= 0.94, "accuracy " + accuracy + ", misses " + misses);
    }
}
