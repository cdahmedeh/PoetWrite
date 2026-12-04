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

import java.util.ArrayList;
import java.util.List;

/**
 * Splits one line of a poem into tokens.
 *
 * This is the only place that decides what a note, an aside or a word is.
 * Syntax highlighting (ui.PoemTokenMaker) and parsing ({@link PoemParser})
 * both call it, so they can't disagree, including on broken input.
 *
 * The syntax, per line:
 * <pre>
 *   text    anything outside brackets or parentheses
 *   [note]  a comment, ignored completely
 *   (aside) background lyrics, highlighted but left out of analysis
 *   // ...  a comment to the end of the line: a reader's note about the
 *           poem, like the one "explain the poem" writes at the top
 * </pre>
 *
 * How it handles mistakes:
 * <ul>
 *   <li>Notes and asides never span lines. An unclosed "[" or "(" runs to the
 *       end of its line.</li>
 *   <li>Inside a note or aside, everything is content up to the matching
 *       closer. Brackets don't nest: "(" inside a note is just text.</li>
 *   <li>A "]" or ")" with nothing to close is an error.</li>
 *   <li>Characters that aren't words, spaces or known punctuation are errors,
 *       but only in the poem's text. Notes and asides accept anything.</li>
 * </ul>
 *
 * Every character of the line belongs to exactly one token, in order.
 */
public final class PoemLexer {
    private PoemLexer() {}

    /** Which part of the line a token is in. */
    public enum Region { TEXT, NOTE, ASIDE, COMMENT }

    /** What a token is. OPEN and CLOSE are the brackets and parentheses themselves. */
    public enum Kind { WORD, PUNCTUATION, SPACE, OPEN, CLOSE, ERROR }

    /**
     * @param start index of the first character in the line
     * @param end   index just past the last character
     */
    public record Token(Kind kind, Region region, int start, int end) {
        public String text(CharSequence line) {
            return line.subSequence(start, end).toString();
        }
    }

    public static List<Token> lex(CharSequence line) {
        List<Token> tokens = new ArrayList<>();
        Region region = Region.TEXT;
        int i = 0;
        int length = line.length();

        while (i < length) {
            char c = line.charAt(i);

            // "//" in the text starts a comment that runs to the end of the line.
            if (region == Region.TEXT && c == '/' && i + 1 < length && line.charAt(i + 1) == '/') {
                tokens.add(new Token(Kind.OPEN, Region.COMMENT, i, i + 2));
                if (i + 2 < length) tokens.add(new Token(Kind.PUNCTUATION, Region.COMMENT, i + 2, length));
                break;
            }

            // Openers and closers.
            if (region == Region.TEXT && (c == '[' || c == '(')) {
                region = c == '[' ? Region.NOTE : Region.ASIDE;
                tokens.add(new Token(Kind.OPEN, region, i, ++i));
                continue;
            }
            if ((region == Region.NOTE && c == ']') || (region == Region.ASIDE && c == ')')) {
                tokens.add(new Token(Kind.CLOSE, region, i, ++i));
                region = Region.TEXT;
                continue;
            }
            if (region == Region.TEXT && (c == ']' || c == ')')) {
                tokens.add(new Token(Kind.ERROR, region, i, ++i));
                continue;
            }

            // Runs of the same kind of character.
            int start = i;
            if (isSpace(c)) {
                while (i < length && isSpace(line.charAt(i))) i++;
                tokens.add(new Token(Kind.SPACE, region, start, i));
            } else if (isWordChar(c)) {
                boolean hasLetterOrDigit = false;
                while (i < length && isWordChar(line.charAt(i))) {
                    hasLetterOrDigit |= Character.isLetterOrDigit(line.charAt(i));
                    i++;
                }
                // A run of only apostrophes or hyphens ("-", "--", "'") is
                // punctuation: a dash or a quote mark, not a word.
                tokens.add(new Token(hasLetterOrDigit ? Kind.WORD : Kind.PUNCTUATION, region, start, i));
            } else if (isPunctuation(c) || region != Region.TEXT) {
                while (i < length && (isPunctuation(line.charAt(i))
                        || (region != Region.TEXT && isOther(line.charAt(i), region)))) {
                    i++;
                }
                tokens.add(new Token(Kind.PUNCTUATION, region, start, i));
            } else {
                tokens.add(new Token(Kind.ERROR, region, start, ++i));
            }
        }
        return tokens;
    }

    /** Whether a line is only a "//" comment, maybe after spaces. */
    public static boolean isCommentLine(CharSequence line) {
        int i = 0;
        while (i < line.length() && isSpace(line.charAt(i))) i++;
        return i + 1 < line.length() && line.charAt(i) == '/' && line.charAt(i + 1) == '/';
    }

    /**
     * Letters (accented ones included), digits, apostrophes and hyphens.
     * Apostrophes and hyphens keep "mind's", "o'er" and "oh-oh" whole.
     */
    static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c)
                || c == '\'' || c == '’'          // ' and ’
                || c == '-' || c == '‐' || c == '‑';
    }

    static boolean isSpace(char c) {
        return c == ' ' || c == '\t' || c == ' ';
    }

    static boolean isPunctuation(char c) {
        return switch (c) {
            case '.', ',', '!', '?', ';', ':', '"',
                 '—', '–', '…',          // — – …
                 '“', '”', '‘' -> true;  // “ ” ‘
            default -> false;
        };
    }

    /**
     * Inside notes and asides, characters with no other category are still
     * content. They're grouped with punctuation so they get the region's
     * colour instead of being flagged.
     */
    private static boolean isOther(char c, Region region) {
        if (isSpace(c) || isWordChar(c)) return false;
        if (region == Region.NOTE) return c != ']';
        return c != ')';
    }
}
