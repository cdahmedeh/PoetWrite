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

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SpellingAlignerTest {

    /** The letters that spell the last {@code sounds} phonemes of a word. */
    private static String spelling(String word, String phonemes, int sounds) {
        List<String> list = List.of(phonemes.split(" "));
        return word.substring(SpellingAligner.letterStart(word, list, list.size() - sounds));
    }

    @Test
    void endings() {
        assertEquals("ness", spelling("powerlessness", "P AW1 ER0 L AH0 S N AH0 S", 3));
        assertEquals("ess", spelling("powerlessness", "P AW1 ER0 L AH0 S N AH0 S", 2));
        assertEquals("ess", spelling("soulless", "S OW1 L L AH0 S", 2));
        assertEquals("ness", spelling("blackness", "B L AE1 K N AH0 S", 3));   // not "kness"
    }

    @Test
    void vowelSpellings() {
        assertEquals("ight", spelling("night", "N AY1 T", 2));
        assertEquals("eigh", spelling("weigh", "W EY1", 1));
        assertEquals("ough", spelling("through", "TH R UW1", 1));
        assertEquals("ear", spelling("near", "N IH1 R", 2));
        assertEquals("ime", spelling("time", "T AY1 M", 2));             // silent e stays with the ending
        assertEquals("ssions", spelling("obsessions", "AH0 B S EH1 SH AH0 N Z", 4));
        assertEquals("tions", spelling("ruminations", "R UW2 M AH0 N EY1 SH AH0 N Z", 4));
    }

    @Test
    void silentLettersAtTheStart() {
        assertArrayEquals(new int[]{0, 2, 5}, SpellingAligner.align("knight", List.of("N", "AY1", "T")));
        assertArrayEquals(new int[]{0, 2, 3, 5}, SpellingAligner.align("psyche", List.of("S", "AY1", "K", "IY0")));
    }

    @Test
    void positionsPointIntoTheWordAsTyped() {
        // The apostrophe is skipped, but positions count it.
        assertEquals("ind's", spelling("mind's", "M AY1 N D Z", 4));
        assertEquals("é", spelling("café", "K AH0 F EY1", 1));
    }
}
