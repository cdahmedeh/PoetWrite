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

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the editor's text into a {@link Poem}.
 *
 * Built entirely on {@link PoemLexer}: a word of the poem is a WORD token
 * in the text region with at least one letter. Whatever the lexer does with
 * broken input, this does the same, so what's highlighted as a note is
 * never analysed as text.
 *
 * Never fails. Any input produces a Poem.
 */
public final class PoemParser {
    private PoemParser() {}

    public static Poem parse(String text) {
        String[] rawLines = text.split("\n", -1);
        List<Line> lines = new ArrayList<>(rawLines.length);

        int stanza = -1;
        boolean previousHadText = false;

        for (int index = 0; index < rawLines.length; index++) {
            String line = rawLines[index];
            List<Word> words = words(line);

            // A stanza is a run of lines with text. Any line without text
            // (blank, or only notes and asides) ends it. A "//" comment line
            // doesn't: it's a note beside the poem, not part of its shape.
            int lineStanza = -1;
            if (!words.isEmpty()) {
                if (!previousHadText) stanza++;
                lineStanza = stanza;
            }
            if (!PoemLexer.isCommentLine(line)) previousHadText = !words.isEmpty();

            lines.add(new Line(index, line, words, lineStanza));
        }
        return new Poem(List.copyOf(lines));
    }

    static List<Word> words(String line) {
        List<Word> words = new ArrayList<>();
        for (PoemLexer.Token token : PoemLexer.lex(line)) {
            if (token.kind() == PoemLexer.Kind.WORD
                    && token.region() == PoemLexer.Region.TEXT
                    && hasLetter(line, token.start(), token.end())) {
                words.add(new Word(token.text(line), token.start(), token.end()));
            }
        }
        return List.copyOf(words);
    }

    private static boolean hasLetter(String line, int start, int end) {
        for (int i = start; i < end; i++) {
            if (Character.isLetter(line.charAt(i))) return true;
        }
        return false;
    }
}
