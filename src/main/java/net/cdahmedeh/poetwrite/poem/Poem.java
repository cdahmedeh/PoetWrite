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

import java.util.List;

/**
 * A parsed poem: one {@link Line} per line of the document, empty lines
 * included, so line i here is line i in the editor.
 */
public record Poem(List<Line> lines) {

    /**
     * One line of the document.
     *
     * @param index  0-based line number in the document
     * @param text   the line's full text, notes and asides included
     * @param words  the words of the poem on this line: no notes, no asides,
     *               no punctuation
     * @param stanza which stanza the line is in, counting from 0, or -1 for
     *               lines without words
     */
    public record Line(int index, String text, List<Word> words, int stanza) {

        /**
         * Whether the line has any words of the poem. A line with only a
         * note or an aside counts as empty.
         */
        public boolean hasText() {
            return !words.isEmpty();
        }

        /** The word that ends the line, for rhyming, or null. */
        public Word lastWord() {
            return words.isEmpty() ? null : words.get(words.size() - 1);
        }
    }

    /**
     * A word in the poem.
     *
     * @param text  as typed, apostrophes and hyphens included
     * @param start index of its first character within the line
     * @param end   index just past its last character within the line
     */
    public record Word(String text, int start, int end) {}
}
