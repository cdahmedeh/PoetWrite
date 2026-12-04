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

package net.cdahmedeh.poetwrite.spelling;

import net.cdahmedeh.poetwrite.lexicon.Lexicon;
import net.cdahmedeh.poetwrite.pronunciation.Pronouncer;
import net.cdahmedeh.poetwrite.spelling.SpellChecker.Correction;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SpellCheckerTest {

    private static final SpellChecker SPELLING;
    private static final Lexicon LEXICON;
    private static final Pronouncer PRONOUNCER;

    static {
        try {
            SPELLING = SpellChecker.load();
            LEXICON = Lexicon.load();
            PRONOUNCER = Pronouncer.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<String> suggest(String word) {
        return SPELLING.suggest(word, 6, LEXICON, PRONOUNCER).stream().map(Correction::word).toList();
    }

    private static String best(String word) {
        return suggest(word).get(0);
    }

    @Test
    void knowsEverydayAndPoeticWords() {
        for (String word : List.of("night", "moonlit", "glimmering", "thee", "thou", "doth", "o'er", "'tis", "ne'er",
                "colour", "color", "dreamt", "I", "a")) {
            assertTrue(SPELLING.isCorrect(word), word);
        }
    }

    @Test
    void worksOutFormsWithApostrophes() {
        for (String word : List.of("mind's", "stars'", "don't", "she'll", "we're", "could've", "won't",
                "lov'd", "whisper'd", "runnin'", "know'st", "'hello'", "mind’s")) {
            assertTrue(SPELLING.isCorrect(word), word);
        }
        assertFalse(SPELLING.isCorrect("freind's"));
    }

    @Test
    void checksEachPartOfAHyphenatedWord() {
        assertTrue(SPELLING.isCorrect("heart-shaped"));
        assertFalse(SPELLING.isCorrect("heart-shapped"));
    }

    @Test
    void numbersAreNeverWrong() {
        assertTrue(SPELLING.isCorrect("1999"));
        assertTrue(SPELLING.isCorrect("4th"));
    }

    @Test
    void catchesMisspellings() {
        for (String word : List.of("teh", "wierd", "recieve", "thier", "alot", "nite", "lonley", "shaddow", "dont")) {
            assertFalse(SPELLING.isCorrect(word), word);
        }
    }

    @Test
    void capitalisedWordsThePronunciationDictionaryKnowsAreNames() {
        assertTrue(SPELLING.isCorrectInPoem("Juliet", false, PRONOUNCER, LEXICON));
        assertTrue(SPELLING.isCorrectInPoem("Toronto", true, PRONOUNCER, LEXICON));
        assertFalse(SPELLING.isCorrectInPoem("juliet", false, PRONOUNCER, LEXICON));
        // At the start of a line, where every word is capitalised, rare ones still count as misspelled.
        assertFalse(SPELLING.isCorrectInPoem("Thier", true, PRONOUNCER, LEXICON));
        assertFalse(SPELLING.isCorrectInPoem("Nite", true, PRONOUNCER, LEXICON));
    }

    @Test
    void suggestsTheIntendedWordFirst() {
        assertEquals("the", best("teh"));
        assertEquals("weird", best("wierd"));
        assertEquals("receive", best("recieve"));
        assertEquals("definitely", best("definately"));
        assertEquals("their", best("thier"));
        assertEquals("occurred", best("occured"));
        assertEquals("rhythm", best("rythm"));
        assertEquals("beautiful", best("beatiful"));
        assertEquals("beautiful", best("butiful"));
        assertEquals("whispered", best("whisperd"));
        assertEquals("lonely", best("lonley"));
    }

    @Test
    void suggestsWordsThatSoundTheSame() {
        assertEquals("night", best("nite"));
        assertEquals("tonight", best("tonite"));
        assertEquals("love", best("luv"));
        assertTrue(suggest("nite").contains("knight"));
    }

    @Test
    void suggestsMissingApostrophesAndSpaces() {
        assertEquals("don't", best("dont"));
        assertEquals("I'm", best("im"));
        assertEquals("a lot", best("alot"));
    }

    @Test
    void keepsTheCaseAndTheEnding() {
        assertEquals("Weird", best("Wierd"));
        assertEquals("WEIRD", best("WIERD"));
        assertEquals("friend's", best("freind's"));
    }

    @Test
    void costsCommonSlipsLess() {
        double swapped = SpellChecker.cost("teh".toCharArray(), "the".toCharArray(), 10);
        double replaced = SpellChecker.cost("tqe".toCharArray(), "the".toCharArray(), 10);
        assertTrue(swapped < replaced);
        double doubled = SpellChecker.cost("shaddow".toCharArray(), "shadow".toCharArray(), 10);
        assertTrue(doubled < 1);
    }
}
