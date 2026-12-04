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

/**
 * A change to the poem, described rather than made: the text from
 * {@code start} to {@code end}, which reads {@code expected}, becomes
 * {@code text}. The editor can show it faded first and then make it, or take
 * it back ({@link EditorArea#preview}), so whatever the wizard offers can be
 * seen in place before it's chosen.
 *
 * @param start    where it starts in the document
 * @param end      where the replaced text ends; {@code start} for an insertion
 * @param expected the text it replaces, to check it's still there
 * @param text     the new text
 * @param caret    where the caret goes afterwards, counted from {@code start},
 *                 or {@link #KEEP} to leave it where it was in the poem
 */
record Edit(int start, int end, String expected, String text, int caret) {

    /** The caret stays where it was, moving only as the text before it does. */
    static final int KEEP = -1;

    Edit {
        if (start < 0 || end < start) throw new IllegalArgumentException("Bad range " + start + ".." + end);
        if (expected == null) expected = "";
        if (text == null) text = "";
        if (caret != KEEP) caret = Math.max(0, Math.min(caret, text.length()));
    }

    /** Text put in at one place, with the caret after it. */
    static Edit insert(int at, String text) {
        return new Edit(at, at, "", text, text.length());
    }

    /** Text replacing what's between two places, with the caret after it. */
    static Edit replace(int start, int end, String expected, String text) {
        return new Edit(start, end, expected, text, text.length());
    }

    /** Where the new text ends, once it's in. */
    int textEnd() {
        return start + text.length();
    }

    /** The same change with other text: what's been written so far, say. */
    Edit withText(String newText) {
        return new Edit(start, end, expected, newText, caret == KEEP ? KEEP : newText.length());
    }

    /**
     * Where a place in the document is once this is made: moved along by
     * the change if it's after it, at the end of the new text if inside it.
     */
    int moved(int offset) {
        if (offset <= start) return offset;
        if (offset >= end) return offset + text.length() - (end - start);
        return textEnd();
    }
}
