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

import net.cdahmedeh.poetwrite.search.WordFinder.Found;
import net.cdahmedeh.poetwrite.search.WordFinder.Kind;
import org.junit.jupiter.api.Test;

import java.util.List;

import static net.cdahmedeh.poetwrite.search.RhymeSearchTest.LEXICON;
import static net.cdahmedeh.poetwrite.search.RhymeSearchTest.PRONOUNCER;
import static org.junit.jupiter.api.Assertions.*;

/** The word finder's ways by sound, spelling, form and length ({@link WordPlay}). */
class WordPlayTest {

    private static List<String> find(String word, Kind kind) {
        return WordFinder.find(word, kind, LEXICON, PRONOUNCER, 40).stream().map(Found::word).toList();
    }

    @Test
    void sameVowelIsAssonanceNotRhyme() {
        List<String> found = find("moon", Kind.SAME_VOWEL);
        assertTrue(found.contains("food") || found.contains("school"), found.toString());
        assertFalse(found.contains("soon"), "a rhyme isn't assonance");
        assertFalse(found.contains("to"), "function words left out");
    }

    @Test
    void sameConsonantsInOrder() {
        List<String> found = find("moon", Kind.SAME_CONSONANTS);
        assertTrue(found.contains("mean") && found.contains("man"), found.toString());
        assertFalse(found.contains("moon"));
        assertTrue(find("listen", Kind.SAME_CONSONANTS).contains("lesson"));
    }

    @Test
    void otherFormsAndCompounds() {
        List<String> moon = find("moon", Kind.FORMS);
        assertTrue(moon.contains("moons") && moon.contains("moonlight"), moon.toString());
        List<String> dark = find("dark", Kind.FORMS);
        assertTrue(dark.contains("darker") && dark.contains("darkness"), dark.toString());
        assertTrue(find("listen", Kind.FORMS).contains("listened"));
    }

    @Test
    void anagramsAndHiddenWords() {
        List<String> anagrams = find("listen", Kind.ANAGRAMS);
        assertTrue(anagrams.contains("silent") && anagrams.contains("enlist"), anagrams.toString());
        List<String> hidden = find("moonlight", Kind.HIDDEN);
        assertTrue(hidden.contains("moon") && hidden.contains("light"), hidden.toString());
    }

    @Test
    void sameMeaningShorterOrLonger() {
        assertTrue(find("listen", Kind.SHORTER).contains("hear"));
        assertTrue(find("dark", Kind.LONGER).contains("gloomy"));
        assertTrue(find("moonlight", Kind.SHORTER).contains("moon"));
    }

    @Test
    void wordsByStress() {
        List<String> iambs = WordPlay.withShape("x/", null, LEXICON, PRONOUNCER, 40).stream().map(Found::word).toList();
        assertTrue(iambs.contains("again") && iambs.contains("away"), iambs.toString());
        assertTrue(WordPlay.withShape("/x", "sea", LEXICON, PRONOUNCER, 40).stream().anyMatch(f -> f.word().equals("ocean")));
        assertTrue(WordPlay.fits("x/", "x?"));
        assertTrue(WordPlay.fits("\\x/", "xx/"), "a secondary stress fits either way");
        assertFalse(WordPlay.fits("/x", "x/"));
    }
}
