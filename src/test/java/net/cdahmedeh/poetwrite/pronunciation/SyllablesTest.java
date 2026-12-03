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

class SyllablesTest {

    private static List<String> phonemes(String text) {
        return List.of(text.split(" "));
    }

    /** Written syllables joined with dots. */
    private static String written(String word, String phonemes) {
        List<String> list = phonemes(phonemes);
        return String.join("·", Syllables.written(word, list, Syllables.split(list)));
    }

    private static String respell(String phonemes) {
        return Syllables.respell(Syllables.split(phonemes(phonemes)));
    }

    @Test
    void splitsBySound() {
        assertEquals(List.of(List.of("P", "EH1", "T"), List.of("R", "AH0"), List.of("F", "AY2", "D")),
                Syllables.split(phonemes("P EH1 T R AH0 F AY2 D")));          // stressed short vowel keeps the T
        assertEquals(List.of(List.of("P", "OW1"), List.of("AH0", "M")),
                Syllables.split(phonemes("P OW1 AH0 M")));
        assertEquals(1, Syllables.split(phonemes("S T R EH1 NG K TH S")).size());
    }

    @Test
    void writtenSyllables() {
        assertEquals("pet·ri·fied", written("petrified", "P EH1 T R AH0 F AY2 D"));
        assertEquals("rab·bit", written("rabbit", "R AE1 B AH0 T"));                       // doubled consonant splits
        assertEquals("hor·ri·fied", written("horrified", "HH AO1 R AH0 F AY2 D"));
        assertEquals("am·bi·tions", written("ambitions", "AE0 M B IH1 SH AH0 N Z"));  // "ti" moves whole
        assertEquals("con·scious·ness", written("consciousness", "K AA1 N SH AH0 S N AH0 S"));
        assertEquals("ex·tra", written("extra", "EH1 K S T R AH0"));
        assertEquals("like·ness", written("likeness", "L AY1 K N AH0 S"));                // silent e stays
        assertEquals("psy·che's", written("psyche's", "S AY1 K IY0 Z"));
        assertEquals("night", written("night", "N AY1 T"));
    }

    @Test
    void respelling() {
        assertEquals("PET-ruh-fyde", respell("P EH1 T R AH0 F AY2 D"));
        assertEquals("POH-uhm", respell("P OW1 AH0 M"));
        assertEquals("dih-PLEE-tuh-buhl", respell("D IH0 P L IY1 T AH0 B AH0 L"));
        assertEquals("NYTE", respell("N AY1 T"));
        assertEquals("MYNDZ", respell("M AY1 N D Z"));
        assertEquals("rih-FLEK-shuhnz", respell("R IH0 F L EH1 K SH AH0 N Z"));
        assertEquals("EYE-luhnd", respell("AY1 L AH0 N D"));
    }
}
