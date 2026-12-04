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

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** "//" comments: a note beside the poem, left out of it. */
class CommentTest {

    @Test
    void aCommentRunsToTheEndOfItsLine() {
        String line = "the moon // a note, [with] (brackets)";
        List<PoemLexer.Token> tokens = PoemLexer.lex(line);
        PoemLexer.Token open = tokens.stream().filter(t -> t.region() == PoemLexer.Region.COMMENT).findFirst().orElseThrow();
        assertEquals("//", open.text(line));
        // Everything after it is comment, brackets included: no notes, no asides, no errors.
        assertTrue(tokens.stream().filter(t -> t.start() >= open.start()).allMatch(t -> t.region() == PoemLexer.Region.COMMENT));
        assertEquals(line.length(), tokens.get(tokens.size() - 1).end());
        assertEquals(List.of("the", "moon"), PoemParser.parse(line).lines().get(0).words().stream().map(Poem.Word::text).toList());
    }

    @Test
    void slashesInsideANoteAreJustText() {
        String line = "[see http://example.com] the moon";
        assertTrue(PoemLexer.lex(line).stream().noneMatch(t -> t.region() == PoemLexer.Region.COMMENT));
        assertFalse(PoemLexer.isCommentLine(line));
        assertTrue(PoemLexer.isCommentLine("   // Subject: the sea"));
    }

    @Test
    void commentLinesDontBreakAStanza() {
        Poem poem = PoemParser.parse("""
                // About this poem
                The city sleeps beneath the rain,
                // a note in the middle
                And every window holds a flame.

                I walked the river's edge again""");
        assertEquals(-1, poem.lines().get(0).stanza());
        assertEquals(0, poem.lines().get(1).stanza());
        assertEquals(-1, poem.lines().get(2).stanza());
        assertEquals(0, poem.lines().get(3).stanza(), "the comment line between doesn't start a new stanza");
        assertEquals(1, poem.lines().get(5).stanza());
    }
}
