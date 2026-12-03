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
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pronunciations written out by hand, so these tests don't need the
 * dictionary.
 */
class RhymeMatcherTest {

    private static Kind compare(String a, String b) {
        return rhyme(a, b).kind();
    }

    private static Rhyme rhyme(String a, String b) {
        return RhymeMatcher.compare(List.of(a.split(" ")), List.of(b.split(" ")));
    }

    @Test
    void perfectRhymes() {
        assertEquals(Kind.FULL, compare("D EY1", "W EY1"));
        assertEquals(Kind.FULL, compare("AH2 N F ER0 G EH1 T AH0 B AH0 L", "R IH0 G R EH1 T AH0 B AH0 L"));
        assertEquals(Kind.FULL, compare("HH ER1 D", "B ER1 D"));                 // heard / bird
    }

    @Test
    void cmuVowelsBeforeRAreTreatedAsOne() {
        assertEquals(Kind.FULL, compare("HH IY1 R", "N IH1 R"));                 // here / near
    }

    @Test
    void assonanceWithSimilarConsonants() {
        assertEquals(Kind.VOWEL, compare("T AY1 M", "M AY1 N"));                    // time / mine
        assertEquals(Kind.VOWEL, compare("M AY1 N D", "T AY1 M"));                  // mind / time
        assertEquals(Kind.VOWEL, compare("D AA1 R K N AH0 S", "HH AA1 R SH N AH0 S")); // darkness / harshness
    }

    @Test
    void oneSyllableAssonanceNeedsOnlyTheVowel() {
        assertEquals(Kind.VOWEL, compare("N AY1 T", "L AY1 F"));                // night / life
        assertEquals(Kind.VOWEL, compare("N OW1", "HH OW1 M"));                 // know / home
        assertEquals(Kind.VOWEL, compare("M AY1 N", "M AY1 L"));                // mine / mile
        assertEquals(Kind.VOWEL, compare("D R IY1 M", "S IY1 M Z"));            // dream / seems
        assertEquals(Kind.VOWEL, compare("R EY1 N", "R IH0 M EY1 N Z"));        // rain / remains
        // Two syllables still need similar consonants.
        assertEquals(Kind.NONE, compare("M AO1 R N IH0 NG", "AO1 R AH0 N JH")); // morning / orange
    }

    @Test
    void assonanceNeedsTheSameVowelsThroughout() {
        // Same stressed vowel, but "-my" isn't "-ness".
        assertEquals(Kind.NONE, compare("R AH1 M IY0", "N AH1 M N AH0 S"));     // rummy / numbness
        assertEquals(Kind.VOWEL, compare("HH AE1 M IY0", "K AE1 N IY0"));       // hammy / canny
        assertEquals(Kind.VOWEL, compare("D AA1 R K N IH0 S", "HH AA1 R SH N AH0 S")); // schwa written IH or AH
    }

    @Test
    void consonance() {
        assertEquals(Kind.CONSONANTS, compare("L AH1 V", "M UW1 V"));                // love / move
        assertEquals(Kind.CONSONANTS, compare("S OW1 L", "AO1 L"));                  // soul / all
    }

    private static final String POWERLESSNESS = "P AW1 ER0 L AH0 S N AH0 S";
    private static final String VASTNESS = "V AE1 S T N AH0 S";
    private static final String SOULLESS = "S OW1 L L AH0 S";

    @Test
    void sharedUnstressedEndings() {
        assertEquals(Kind.ENDING, compare("R IH0 F L EH1 K SH AH0 N Z", "R UW2 M AH0 N EY1 SH AH0 N Z"));
        assertEquals(Kind.ENDING, compare("D AA1 R K N AH0 S", "K AA1 N SH AH0 S N AH0 S")); // darkness / consciousness
        assertEquals(Kind.ENDING, compare(POWERLESSNESS, VASTNESS));
        assertEquals(Kind.ENDING, compare(SOULLESS, POWERLESSNESS));   // different consonant before -ess
    }

    @Test
    void grammaticalEndingsAloneDoNotRhyme() {
        assertEquals(Kind.NONE, compare("S IH1 NG IH0 NG", "R AH1 N IH0 NG"));       // singing / running
        assertEquals(Kind.NONE, compare("W AA1 N T IH0 D", "N IY1 D IH0 D"));        // wanted / needed: T vs D
    }

    /** Which sounds are shared: what the editor underlines. */
    @Test
    void sharedSounds() {
        // powerlessness shares N AH S ("ness") with vastness...
        Rhyme withVastness = rhyme(POWERLESSNESS, VASTNESS);
        assertEquals(6, withVastness.startA());
        assertEquals(4, withVastness.startB());
        // ...but only AH S ("ess") with soulless.
        Rhyme withSoulless = rhyme(SOULLESS, POWERLESSNESS);
        assertEquals(4, withSoulless.startA());
        assertEquals(7, withSoulless.startB());
        // Full and vowel rhymes share the whole ending, from the stressed vowel.
        assertEquals(1, rhyme("D EY1", "W EY1").startA());
        assertEquals(1, rhyme("T AY1 M", "M AY1 N").startA());
        // Consonant rhymes share what follows the vowel.
        assertEquals(2, rhyme("L AH1 V", "M UW1 V").startA());
    }

    @Test
    void nonRhymes() {
        assertEquals(Kind.NONE, compare("T AY1 M", "S EY1 F"));                     // time / safe
        assertEquals(Kind.NONE, compare("L IH1 V", "AH2 N P R IH0 D IH1 K T AH0 B AH0 L")); // live / unpredictable
        assertEquals(Kind.NONE, compare("M AO1 R N IH0 NG", "AO1 R AH0 N JH"));     // morning / orange
        assertEquals(Kind.NONE, compare("W AA1 T ER0", "OW1 V ER0"));               // water / over
        assertEquals(Kind.NONE, compare("R EH1 F Y UW0 JH", "R IH0 F L EH1 K SH AH0 N Z"));
    }

    @Test
    void tailStartsAtTheLastStressedVowel() {
        assertEquals(4, RhymeMatcher.tailStart(List.of("HH", "AA1", "R", "T", "EY2", "K")));   // heartache -> EY K
        assertEquals(-1, RhymeMatcher.tailStart(List.of("SH")));
    }

    @Test
    void letters() {
        assertEquals("A", RhymeScheme.letterFor(0));
        assertEquals("Z", RhymeScheme.letterFor(25));
        assertEquals("AA", RhymeScheme.letterFor(26));
    }
}
