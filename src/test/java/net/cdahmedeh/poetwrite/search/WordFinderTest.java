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

package net.cdahmedeh.poetwrite.search;

import net.cdahmedeh.poetwrite.search.WordFinder.Alliterating;
import net.cdahmedeh.poetwrite.search.WordFinder.Found;
import net.cdahmedeh.poetwrite.search.WordFinder.Kind;
import org.junit.jupiter.api.Test;

import java.util.List;

import static net.cdahmedeh.poetwrite.search.RhymeSearchTest.LEXICON;
import static net.cdahmedeh.poetwrite.search.RhymeSearchTest.PRONOUNCER;
import static org.junit.jupiter.api.Assertions.*;

class WordFinderTest {

    private static List<String> find(String word, Kind kind) {
        return WordFinder.find(word, kind, LEXICON, PRONOUNCER, 40).stream().map(Found::word).toList();
    }

    @Test
    void byMeaning() {
        assertTrue(find("dark", Kind.SAME_MEANING).contains("dim"));
        assertTrue(find("dark", Kind.OPPOSITE).contains("light"));
        assertTrue(find("gloomy", Kind.OPPOSITE).contains("light"));    // through its head, "dark"
        assertTrue(find("tree", Kind.NARROWER).contains("oak"));
        assertTrue(find("oak", Kind.BROADER).contains("tree"));
        assertTrue(find("tree", Kind.PARTS).contains("trunk"));
        assertTrue(find("petal", Kind.WHOLES).contains("corolla"));
        assertTrue(find("sleep", Kind.ASSOCIATED).contains("sleepy"));
    }

    @Test
    void byMeaningUsesTheDictionaryForm() {
        assertTrue(find("darker", Kind.OPPOSITE).contains("light"));
    }

    @Test
    void leavesOutHyphenatedCompounds() {
        assertTrue(find("dark", Kind.OPPOSITE).stream().noneMatch(w -> w.contains("-")));
    }

    @Test
    void soundsTheSame() {
        assertEquals(List.of("knight"), find("night", Kind.SOUNDS_THE_SAME));    // not "nite"
        assertTrue(find("there", Kind.SOUNDS_THE_SAME).contains("their"));
        assertTrue(find("rain", Kind.SOUNDS_THE_SAME).containsAll(List.of("reign", "rein")));
    }

    @Test
    void soundsLike() {
        List<String> night = find("night", Kind.SOUNDS_LIKE);
        assertTrue(night.containsAll(List.of("might", "light", "knife")), night.toString());
        assertFalse(night.contains("knight"));       // that sounds the same
        assertFalse(night.contains("nights"));       // just a form of it
        // A consonant swap is nearer than a vowel swap.
        assertTrue(night.indexOf("light") < night.indexOf("not") || !night.contains("not"));
    }

    @Test
    void distance() {
        assertEquals(0.0, WordFinder.distance(List.of("N", "AY", "T"), List.of("N", "AY", "T")), 1e-9);
        assertEquals(0.25, WordFinder.distance(List.of("N", "AY", "T"), List.of("N", "AY", "D")), 1e-9);
        assertEquals(1.0, WordFinder.distance(List.of("N", "AY", "T"), List.of("N", "AY")), 1e-9);
    }

    @Test
    void alliteration() {
        List<String> gold = WordFinder.alliterating("gold", "bright", LEXICON, PRONOUNCER, 20).stream()
                .map(Alliterating::word).toList();
        assertTrue(gold.containsAll(List.of("glittering", "gleaming", "glow")), gold.toString());
        assertTrue(gold.stream().allMatch(w -> w.startsWith("g")));
        List<String> shiver = WordFinder.alliterating("shiver", "dark", LEXICON, PRONOUNCER, 20).stream()
                .map(Alliterating::word).toList();
        assertTrue(shiver.contains("shadow"));
    }

    @Test
    void alliterationLeavesOutLooseLinks() {
        // "fear" is another feeling, like love: an indirect link.
        List<String> love = WordFinder.alliterating("fire", "love", LEXICON, PRONOUNCER, 20).stream()
                .map(Alliterating::word).toList();
        assertFalse(love.contains("fear"));
    }

    @Test
    void stressShapes() {
        assertEquals("x/", WordFinder.stressShape(List.of("AH0", "W", "EY1")));
        assertEquals("/x", WordFinder.stressShape(List.of("D", "AA1", "R", "K", "N", "AH0", "S")));
        assertEquals("\\x/", WordFinder.stressShape(List.of("AH2", "N", "D", "ER0", "S", "T", "AE1", "N", "D")));
        assertEquals("/", WordFinder.stressShape(List.of("DH", "AH0")));
    }

    @Test
    void startSound() {
        assertEquals("SH", WordFinder.startSound(List.of("SH", "IH1", "V", "ER0")));
        assertEquals("vowel", WordFinder.startSound(List.of("AH0", "W", "EY1")));
    }
}
