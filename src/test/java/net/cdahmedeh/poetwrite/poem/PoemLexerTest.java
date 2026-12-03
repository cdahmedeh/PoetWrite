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

package net.cdahmedeh.poetwrite.poem;

import net.cdahmedeh.poetwrite.poem.PoemLexer.Token;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class PoemLexerTest {

    /**
     * Each token as kind/region:text, so expectations read like the line.
     * Region is a single letter: T, N or A.
     */
    private static String describe(String line) {
        return PoemLexer.lex(line).stream()
                .map(t -> t.kind() + "/" + t.region().name().charAt(0) + ":" + t.text(line))
                .collect(Collectors.joining(" "));
    }

    @Test
    void wordsPunctuationAndSpaces() {
        assertEquals("WORD/T:Petrified PUNCTUATION/T:, SPACE/T:  WORD/T:mind's",
                describe("Petrified, mind's"));
    }

    @Test
    void notesAndAsides() {
        assertEquals("WORD/T:sing SPACE/T:  OPEN/A:( WORD/A:really CLOSE/A:) SPACE/T:  OPEN/N:[ WORD/N:hi CLOSE/N:]",
                describe("sing (really) [hi]"));
    }

    @Test
    void unclosedNoteRunsToTheEndOfTheLine() {
        assertEquals("OPEN/N:[ WORD/N:Verse SPACE/N:  WORD/N:1", describe("[Verse 1"));
    }

    @Test
    void strayClosersAreErrors() {
        assertEquals("WORD/T:end ERROR/T:) SPACE/T:  ERROR/T:]", describe("end) ]"));
    }

    @Test
    void bracketsDoNotNest() {
        // "(" inside a note is just note text; the note ends at the first "]".
        assertEquals("OPEN/N:[ WORD/N:a SPACE/N:  PUNCTUATION/N:( WORD/N:b PUNCTUATION/N:) CLOSE/N:]",
                describe("[a (b)]"));
    }

    @Test
    void oddCharactersAreErrorsOnlyInTheText() {
        assertEquals("WORD/T:a ERROR/T:* WORD/T:b", describe("a*b"));
        assertEquals("OPEN/N:[ WORD/N:a PUNCTUATION/N:* WORD/N:b CLOSE/N:]", describe("[a*b]"));
    }

    @Test
    void dashesAndQuotesAloneArePunctuation() {
        assertEquals("WORD/T:yes SPACE/T:  PUNCTUATION/T:-- SPACE/T:  WORD/T:no", describe("yes -- no"));
    }

    @Test
    void accentsAndCurlyApostrophesStayInWords() {
        assertEquals("WORD/T:café SPACE/T:  WORD/T:o’er", describe("café o’er"));
    }

    @Test
    void everyCharacterBelongsToExactlyOneToken() {
        for (String line : List.of("", "a", "[x", "(y", "a)b]c", "[(])", "\t[note] (aside) text!", "—…“”")) {
            List<Token> tokens = PoemLexer.lex(line);
            int position = 0;
            for (Token token : tokens) {
                assertEquals(position, token.start());
                assertTrue(token.end() > token.start());
                position = token.end();
            }
            assertEquals(line.length(), position);
        }
    }
}
