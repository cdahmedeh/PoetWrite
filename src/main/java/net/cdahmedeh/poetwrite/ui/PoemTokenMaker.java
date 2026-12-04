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

package net.cdahmedeh.poetwrite.ui;

import net.cdahmedeh.poetwrite.poem.PoemLexer;
import org.fife.ui.rsyntaxtextarea.AbstractTokenMaker;
import org.fife.ui.rsyntaxtextarea.Token;
import org.fife.ui.rsyntaxtextarea.TokenMap;

import javax.swing.text.Segment;

/**
 * Syntax highlighting for poems. All the decisions are made by
 * {@link PoemLexer}, the same lexer the parser uses; this class only maps
 * its tokens to RSyntaxTextArea's token types, which EditorArea colours:
 *
 * <pre>
 *   [ ] ( )           SEPARATOR                    grey
 *   note content      COMMENT_MULTILINE            blue-grey, semibold
 *   aside content     LITERAL_STRING_DOUBLE_QUOTE  green
 *   // and a comment  COMMENT_EOL                  soft grey, italic
 *   words             IDENTIFIER                   editor text colour
 *   punctuation       OPERATOR                     muted red-brown
 *   errors            ERROR_CHAR                   RSyntaxTextArea's default
 * </pre>
 *
 * Notes and asides never span lines, so every line starts fresh.
 */
public class PoemTokenMaker extends AbstractTokenMaker {

    public static final String SYNTAX_STYLE = "text/poem";

    @Override
    public TokenMap getWordsToHighlight() {
        return new TokenMap();   // no keywords in a poem
    }

    @Override
    public Token getTokenList(Segment text, int initialTokenType, int startOffset) {
        resetTokenList();

        for (PoemLexer.Token token : PoemLexer.lex(text)) {
            int arrayStart = text.offset + token.start();
            int arrayEnd = text.offset + token.end() - 1;    // inclusive, as RSyntaxTextArea wants
            addToken(text, arrayStart, arrayEnd, typeOf(token), startOffset + token.start());
        }

        addNullToken();
        return firstToken;
    }

    private static int typeOf(PoemLexer.Token token) {
        if (token.region() == PoemLexer.Region.COMMENT) return Token.COMMENT_EOL;
        if (token.kind() == PoemLexer.Kind.OPEN || token.kind() == PoemLexer.Kind.CLOSE) {
            return Token.SEPARATOR;
        }
        return switch (token.region()) {
            case NOTE -> Token.COMMENT_MULTILINE;
            case ASIDE -> Token.LITERAL_STRING_DOUBLE_QUOTE;
            case COMMENT -> Token.COMMENT_EOL;
            case TEXT -> switch (token.kind()) {
                case WORD -> Token.IDENTIFIER;
                case PUNCTUATION -> Token.OPERATOR;
                case SPACE -> Token.WHITESPACE;
                default -> Token.ERROR_CHAR;
            };
        };
    }
}
