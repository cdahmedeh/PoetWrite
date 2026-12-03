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

import net.cdahmedeh.poetwrite.poem.Poem.Line;
import net.cdahmedeh.poetwrite.poem.Poem.Word;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class PoemParserTest {

    private static String words(Line line) {
        return line.words().stream().map(Word::text).collect(Collectors.joining(" "));
    }

    @Test
    void wordsLeaveOutNotesAsidesAndPunctuation() {
        Line line = PoemParser.parse("We are going to (really) sing this song. [A Comment Here]").lines().get(0);
        assertEquals("We are going to sing this song", words(line));
        assertEquals("song", line.lastWord().text());
    }

    @Test
    void linesWithOnlyNotesOrAsidesHaveNoText() {
        List<Line> lines = PoemParser.parse("[Verse 1]\n(oh-oh)\n   \n...\nwords").lines();
        assertFalse(lines.get(0).hasText());
        assertFalse(lines.get(1).hasText());
        assertFalse(lines.get(2).hasText());
        assertFalse(lines.get(3).hasText());
        assertTrue(lines.get(4).hasText());
    }

    @Test
    void anUnclosedNoteHidesTheRestOfItsLineOnly() {
        List<Line> lines = PoemParser.parse("before [unclosed note\nafter").lines();
        assertEquals("before", words(lines.get(0)));
        assertEquals("after", words(lines.get(1)));
    }

    @Test
    void numbersAloneAreNotWords() {
        assertEquals("verse", words(PoemParser.parse("1999 verse").lines().get(0)));
    }

    @Test
    void oneLinePerDocumentLineIncludingTheLastEmptyOne() {
        Poem poem = PoemParser.parse("a\n\nb\n");
        assertEquals(4, poem.lines().size());
        assertEquals(2, poem.lines().get(2).index());
    }

    @Test
    void stanzasAreSeparatedByLinesWithoutText() {
        List<Line> lines = PoemParser.parse("one\ntwo\n\n[Verse 2]\nthree\n(aside)\nfour").lines();
        assertEquals(0, lines.get(0).stanza());
        assertEquals(0, lines.get(1).stanza());
        assertEquals(-1, lines.get(2).stanza());
        assertEquals(-1, lines.get(3).stanza());
        assertEquals(1, lines.get(4).stanza());
        assertEquals(-1, lines.get(5).stanza());
        assertEquals(2, lines.get(6).stanza());
    }

    @Test
    void wordPositionsPointIntoTheLine() {
        Line line = PoemParser.parse("  sky (oh) blue").lines().get(0);
        Word blue = line.words().get(1);
        assertEquals("blue", line.text().substring(blue.start(), blue.end()));
    }
}
