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

import javax.swing.text.BadLocationException;
import javax.swing.text.Element;
import java.util.List;

/**
 * Where generated text goes in the poem, for generative writing, the AI and
 * the word tools alike. Each method works out the {@link Edit} without making
 * it, from where the caret is now: the editor shows it faded while it's
 * highlighted, and makes it, as one undoable edit, when it's chosen.
 *
 * Each returns null when the place it would change isn't what it was.
 */
final class Insert {

    private Insert() {}

    /**
     * Lines on their own: on the caret's line if it's blank, else on a new
     * line after it. A stanza gets a blank line before it unless there's
     * one already.
     */
    static Edit lines(EditorArea editor, List<String> lines, boolean stanza) {
        Element root = editor.getDocument().getDefaultRootElement();
        int index = editor.getCaretLineNumber();
        Element line = root.getElement(index);
        String text = String.join("\n", lines);
        int lineEnd = line.getEndOffset() - 1;
        if (editor.lineText(index).isBlank()) {
            boolean blankBefore = index == 0 || editor.lineText(index - 1).isBlank();
            String insert = (stanza && !blankBefore ? "\n" : "") + text;
            return Edit.replace(line.getStartOffset(), lineEnd, editor.lineText(index), insert);
        }
        return Edit.insert(lineEnd, (stanza ? "\n\n" : "\n") + text);
    }

    /** A phrase typed at the caret (over any selection), with a space before it if it would touch a word. */
    static Edit atCaret(EditorArea editor, String phrase) {
        int start = editor.getSelectionStart(), end = editor.getSelectionEnd();
        String text = phrase;
        try {
            if (start > 0 && Character.isLetterOrDigit(editor.getDocument().getText(start - 1, 1).charAt(0))) text = " " + phrase;
            return Edit.replace(start, end, editor.getDocument().getText(start, end - start), text);
        } catch (BadLocationException e) {
            return null;
        }
    }

    /** Lines {@code first} to {@code last} as new text, if line {@code first} still reads {@code expected}. */
    static Edit replaceLines(EditorArea editor, int first, int last, String expected, String text) {
        Element root = editor.getDocument().getDefaultRootElement();
        if (first < 0 || last >= root.getElementCount() || first > last) return null;
        if (expected != null && !editor.lineText(first).equals(expected)) return null;
        int start = root.getElement(first).getStartOffset(), end = root.getElement(last).getEndOffset() - 1;
        return replace(editor, start, end, null, text);
    }

    /** The text from {@code start} to {@code end} as new text, if it still reads {@code expected} (null: anything). */
    static Edit replace(EditorArea editor, int start, int end, String expected, String text) {
        try {
            String there = editor.getDocument().getText(start, end - start);
            if (expected != null && !there.equals(expected)) return null;
            return Edit.replace(start, end, there, text);
        } catch (BadLocationException e) {
            return null;
        }
    }

    /** Text at the end of the poem, after a blank line. */
    static Edit atEnd(EditorArea editor, String text) {
        int length = editor.getDocument().getLength();
        String all = editor.getText();
        String gap = all.isBlank() ? "" : all.endsWith("\n\n") ? "" : all.endsWith("\n") ? "\n" : "\n\n";
        return Edit.insert(length, gap + text);
    }

    /**
     * "//" comment lines at the top of the poem, in place of any there
     * already, with a blank line after them. The caret stays where it was.
     */
    static Edit commentsAtTop(EditorArea editor, List<String> comments) {
        Element root = editor.getDocument().getDefaultRootElement();
        int lines = 0;
        while (lines < root.getElementCount() && PoemLexer.isCommentLine(editor.lineText(lines))) lines++;
        // The blank line after the old comments goes too: a new one comes with them.
        int replaced = lines;
        if (lines > 0 && lines < root.getElementCount() && editor.lineText(lines).isBlank()) replaced++;
        int end = replaced == 0 ? 0 : Math.min(root.getElement(replaced - 1).getEndOffset(), editor.getDocument().getLength());
        StringBuilder text = new StringBuilder();
        for (String c : comments) text.append(c.startsWith("//") ? c : "// " + c).append('\n');
        boolean poemFollows = end < editor.getDocument().getLength();
        if (poemFollows || editor.getDocument().getLength() > 0) text.append('\n');
        Edit edit = replace(editor, 0, end, null, text.toString());
        return edit == null ? null : new Edit(edit.start(), edit.end(), edit.expected(), edit.text(), Edit.KEEP);
    }
}
