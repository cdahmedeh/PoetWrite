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

import net.cdahmedeh.poetwrite.analysis.PoemAnalysis;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.LineAnalysis;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.Stanza;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.Element;
import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.util.Map;

/**
 * The strip left of the editor with three columns: line number, rhyme
 * letter and syllable count.
 *
 * Line numbers count only lines with words, so a blank line or a line with
 * just a [note] gets no number. Rhyme letters are coloured per group, and
 * a slant rhyme gets a mark after its letter: "A=" when only the
 * unstressed ending is the same (reflections / ruminations), "A~" for the
 * other slant rhymes (night / life, love / move).
 *
 * Hovering a row opens a popup describing that line's rhyme: its letter,
 * the letters it rhymes on, full or slant, and the lines it rhymes with.
 *
 * Installed as the scroll pane's row header, so it scrolls with the text
 * and shares its coordinates: each label is drawn at the y the editor puts
 * that line at. A wrapped line gets its labels on its first row only.
 *
 * RSyntaxTextArea's own gutter can't do this: with line wrap on, it draws
 * plain line numbers and nothing else.
 *
 * Two inputs, both set on the Event Dispatch Thread:
 * <ul>
 *   <li>{@link #setNumbering}: line numbers, recomputed on every keystroke
 *       (cheap), so they're never stale.</li>
 *   <li>{@link #setAnalysis}: syllables and rhymes, from the background.
 *       Usually a keystroke behind; {@link PoemAnalysis#find} copes.</li>
 * </ul>
 */
public class PoemGutter extends JComponent {

    // Padding on the outer edges and between columns.
    private static final int HORIZONTAL_PADDING = 8;
    private static final int COLUMN_GAP = 12;

    // Space between the divider and the text, kept inside the gutter so the
    // current-line highlight runs unbroken across it.
    private static final int DIVIDER_TEXT_GAP = 4;

    // Minimum widths, so the gutter doesn't jump as numbers grow or as the
    // first analysis arrives.
    private static final int MIN_LINE_NUMBER_DIGITS = 2;
    private static final int MIN_SYLLABLE_DIGITS = 2;
    private static final int MIN_RHYME_LETTERS = 1;

    // Pushes the rhyme letters into the gap before the syllable column.
    // Must stay below COLUMN_GAP.
    private static final int RHYME_LETTER_NUDGE = 4;

    private static final String SYLLABLE_HEADER = "Σ";   // Σ
    private static final String RHYME_HEADER = "♪";      // ♪

    private final EditorArea editor;
    private PoemAnalysis numbering = PoemAnalysis.EMPTY;
    private PoemAnalysis analysis = PoemAnalysis.EMPTY;
    private JComponent header;

    public PoemGutter(EditorArea editor) {
        this.editor = editor;
        setFont(Theme.editorFont());

        // Lines move when text changes and when the window is resized (wrap
        // points move). The current line number is darker, so caret moves
        // repaint too.
        editor.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { refresh(); }
            @Override public void removeUpdate(DocumentEvent e) { refresh(); }
            @Override public void changedUpdate(DocumentEvent e) {}
        });
        editor.addCaretListener(e -> repaint());
        editor.addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent e) { refresh(); }
        });

        ToolTipManager.sharedInstance().registerComponent(this);
    }

    public void setNumbering(PoemAnalysis numbering) {
        this.numbering = numbering;
        refresh();
    }

    public void setAnalysis(PoemAnalysis analysis) {
        this.analysis = analysis;
        refresh();
    }

    private void refresh() {
        revalidate();
        repaint();
        if (header != null) header.repaint();
    }

    // -------------------------------------------------------------------------
    // Layout

    @Override
    public Dimension getPreferredSize() {
        FontMetrics metrics = getFontMetrics(getFont());
        int width = HORIZONTAL_PADDING
                + numberColumnWidth(metrics)
                + rhymeColumnWidth(metrics)
                + syllableColumnWidth(metrics)
                + HORIZONTAL_PADDING
                + DIVIDER_TEXT_GAP;
        return new Dimension(width, editor.getPreferredSize().height);
    }

    /** Right edges of the three columns, left to right. */
    private record Columns(int number, int rhyme, int syllables) {}

    private Columns columns(FontMetrics metrics) {
        int number = HORIZONTAL_PADDING + numberColumnWidth(metrics);
        int rhyme = number + rhymeColumnWidth(metrics);
        int syllables = rhyme + syllableColumnWidth(metrics);
        return new Columns(number, rhyme, syllables);
    }

    private int numberColumnWidth(FontMetrics metrics) {
        int highest = 0;
        for (LineAnalysis line : numbering.lines()) highest = Math.max(highest, line.number());
        int digits = Math.max(MIN_LINE_NUMBER_DIGITS, String.valueOf(highest).length());
        return digits * widest(metrics, '0', '9');
    }

    private int rhymeColumnWidth(FontMetrics metrics) {
        int letters = MIN_RHYME_LETTERS;
        for (LineAnalysis line : analysis.lines()) letters = Math.max(letters, line.letter().length());
        return COLUMN_GAP + letters * widest(metrics, 'A', 'Z') + markWidth(metrics);
    }

    // Room for the mark after a slant rhyme's letter ("A~"). Letters stay
    // lined up in a column; the mark hangs to their right.
    private static int markWidth(FontMetrics metrics) {
        return Math.max(metrics.stringWidth(RhymePopup.SLANT_MARK), metrics.stringWidth(RhymePopup.SAME_ENDING_MARK));
    }

    private int syllableColumnWidth(FontMetrics metrics) {
        int highest = 0;
        for (LineAnalysis line : analysis.lines()) highest = Math.max(highest, line.syllables());
        int digits = Math.max(MIN_SYLLABLE_DIGITS, String.valueOf(highest).length());
        return COLUMN_GAP + digits * widest(metrics, '0', '9');
    }

    private static int widest(FontMetrics metrics, char from, char to) {
        int widest = 0;
        for (char c = from; c <= to; c++) widest = Math.max(widest, metrics.charWidth(c));
        return widest;
    }

    // -------------------------------------------------------------------------
    // Painting

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g;
        Rectangle clip = g2.getClipBounds();

        g2.setColor(editor.getBackground());
        g2.fillRect(clip.x, clip.y, clip.width, clip.height);

        paintCurrentLineHighlight(g2);

        int dividerX = getWidth() - 1 - DIVIDER_TEXT_GAP;
        g2.setColor(Theme.DIVIDER);
        g2.drawLine(dividerX, clip.y, dividerX, clip.y + clip.height);

        applyTextHints(g2);
        g2.setFont(getFont());
        FontMetrics metrics = g2.getFontMetrics();
        Columns columns = columns(metrics);

        Element root = editor.getDocument().getDefaultRootElement();
        int caretLine = editor.getCaretLineNumber();
        int firstLine = Math.max(0, root.getElementIndex(editor.viewToModel2D(new Point(0, clip.y))));
        int[] preview = editor.previewLines();

        for (int line = firstLine; line < root.getElementCount(); line++) {
            Rectangle2D row;
            try {
                row = editor.modelToView2D(root.getElement(line).getStartOffset());
            } catch (BadLocationException e) {
                break;
            }
            if (row == null || row.getY() > clip.y + clip.height) break;
            // Lines the wizard is only offering: their numbers faded, like their text.
            if (preview != null && line >= preview[0] && line <= preview[1]) {
                paintFaded(g2, line, row, metrics, columns, caretLine);
                continue;
            }

            int baseline = (int) row.getY() + metrics.getAscent();

            int number = line < numbering.lines().size() ? numbering.lines().get(line).number() : 0;
            if (number > 0) {
                String text = String.valueOf(number);
                g2.setColor(line == caretLine ? Theme.GUTTER_CURRENT_LINE_NUMBER : Theme.GUTTER_LINE_NUMBER);
                g2.drawString(text, columns.number - metrics.stringWidth(text), baseline);
            } else {
                // A line without text has no syllables or rhyme either, even
                // if a stale analysis still has some.
                continue;
            }

            LineAnalysis info = analysis.find(line, editor.lineText(line));
            if (info == null) continue;

            if (info.hasRhyme()) {
                String letter = info.letter();
                int letterEnd = columns.rhyme + RHYME_LETTER_NUDGE - markWidth(metrics);
                g2.setColor(Theme.rhymeColour(letter));
                g2.drawString(letter, letterEnd - metrics.stringWidth(letter), baseline);
                g2.drawString(RhymePopup.mark(info), letterEnd, baseline);
            }
            if (info.hasSyllables()) {
                String text = String.valueOf(info.syllables());
                g2.setColor(Theme.GUTTER_SYLLABLES);
                g2.drawString(text, columns.syllables - metrics.stringWidth(text), baseline);
            }
        }
    }

    /** A previewed line's numbers, drawn and then faded with the editor's background. */
    private void paintFaded(Graphics2D g2, int line, Rectangle2D row, FontMetrics metrics, Columns columns, int caretLine) {
        int baseline = (int) row.getY() + metrics.getAscent();
        int number = line < numbering.lines().size() ? numbering.lines().get(line).number() : 0;
        if (number > 0) {
            String text = String.valueOf(number);
            g2.setColor(Theme.GUTTER_LINE_NUMBER);
            g2.drawString(text, columns.number - metrics.stringWidth(text), baseline);
            LineAnalysis info = analysis.find(line, editor.lineText(line));
            if (info != null && info.hasRhyme()) {
                String letter = info.letter();
                int letterEnd = columns.rhyme + RHYME_LETTER_NUDGE - markWidth(metrics);
                g2.setColor(Theme.rhymeColour(letter));
                g2.drawString(letter, letterEnd - metrics.stringWidth(letter), baseline);
            }
            if (info != null && info.hasSyllables()) {
                String text2 = String.valueOf(info.syllables());
                g2.setColor(Theme.GUTTER_SYLLABLES);
                g2.drawString(text2, columns.syllables - metrics.stringWidth(text2), baseline);
            }
        }
        Color background = editor.getBackground();
        g2.setColor(new Color(background.getRed(), background.getGreen(), background.getBlue(), Theme.PREVIEW_FADE));
        g2.fillRect(0, (int) row.getY(), getWidth() - 1, (int) Math.ceil(row.getHeight()));
    }

    /**
     * Continues the editor's current-line highlight across the gutter. Uses
     * the caret's visual row, so on a wrapped line it matches the editor.
     * Like the editor, hidden while there's a selection.
     */
    private void paintCurrentLineHighlight(Graphics2D g2) {
        if (!editor.getHighlightCurrentLine() || editor.getSelectionStart() != editor.getSelectionEnd()) return;
        try {
            Rectangle2D caret = editor.modelToView2D(editor.getCaretPosition());
            if (caret != null) {
                g2.setColor(editor.getCurrentLineHighlightColor());
                g2.fillRect(0, (int) caret.getY(), getWidth(), (int) caret.getHeight());
            }
        } catch (BadLocationException e) {
            // Skipped for this paint; the next one catches up.
        }
    }

    /** Matches the desktop's font smoothing, so the gutter text looks like the editor's. */
    private static void applyTextHints(Graphics2D g2) {
        Map<?, ?> hints = (Map<?, ?>) Toolkit.getDefaultToolkit().getDesktopProperty("awt.font.desktophints");
        if (hints != null) {
            g2.addRenderingHints(hints);
        } else {
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        }
    }

    // -------------------------------------------------------------------------
    // Hover popup

    /**
     * The popup for the row under the pointer, or null for rows without
     * text. Headed "Line 9  10 syllables", then where it sits ("Stanza 3,
     * line 1 of 4 · Verse 3 - Rap"), how the line rhymes
     * ({@link RhymePopup}), its rhythm and its sound patterns
     * ({@link SoundPopup}), a group each.
     */
    @Override
    public String getToolTipText(MouseEvent event) {
        int line = lineAt(event.getY());
        if (line < 0 || line >= numbering.lines().size() || numbering.lines().get(line).number() == 0) {
            return null;
        }

        LineAnalysis info = analysis.find(line, editor.lineText(line));
        if (info == null || info.syllables() < 0) return null;    // dictionary still loading

        Popups popup = new Popups().heading(Strings.HOVER_LINE_HEADING.formatted(info.number()),
                info.syllables() == 1 ? Strings.PREVIEW_ONE_SYLLABLE : Strings.PREVIEW_SYLLABLES.formatted(info.syllables()));
        Stanza stanza = info.stanza();
        if (stanza != null) {
            String where = Strings.HOVER_STANZA_VALUE.formatted(stanza.number(), stanza.line(), stanza.lines());
            if (stanza.title() != null) where += " &nbsp;\u00B7&nbsp; " + Popups.escape(stanza.title());
            popup.row(Strings.HOVER_STANZA, where).section();
        }
        RhymePopup.addRows(popup, info);
        return SoundPopup.addRows(popup, info).build();
    }

    /** Opens the popup just under the hovered row, lined up with the gutter's numbers. */
    @Override
    public Point getToolTipLocation(MouseEvent event) {
        int line = lineAt(event.getY());
        if (line < 0) return null;
        try {
            Rectangle2D row = editor.modelToView2D(
                    editor.getDocument().getDefaultRootElement().getElement(line).getStartOffset());
            if (row == null) return null;
            int x = HORIZONTAL_PADDING - Theme.POPUP_PADDING.left;
            int y = (int) Math.round(row.getY() + row.getHeight() * (1 + Theme.POPUP_ROW_GAP));
            return new Point(x, y);
        } catch (BadLocationException e) {
            return null;
        }
    }

    /** The document line at a y position, or -1 below the last line. */
    private int lineAt(int y) {
        Element root = editor.getDocument().getDefaultRootElement();
        int offset = editor.viewToModel2D(new Point(0, y));
        int line = root.getElementIndex(offset);
        try {
            Rectangle2D last = editor.modelToView2D(editor.getDocument().getLength());
            if (last != null && y > last.getY() + last.getHeight()) return -1;
        } catch (BadLocationException e) {
            return -1;
        }
        return line;
    }

    // -------------------------------------------------------------------------
    // Header strip

    /**
     * The fixed strip above the gutter: ♪ over the rhyme letters, Σ over
     * the syllable counts. Install as the scroll pane's upper-left corner,
     * together with {@link #createTextHeader()}; JScrollPane only shows a
     * corner when both neighbouring headers exist.
     */
    public JComponent createHeader() {
        header = new JComponent() {
            @Override
            public Dimension getPreferredSize() {
                return new Dimension(0, editor.getLineHeight());
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g;
                g2.setColor(editor.getBackground());
                g2.fillRect(0, 0, getWidth(), getHeight());

                g2.setColor(Theme.DIVIDER);
                int dividerX = getWidth() - 1 - DIVIDER_TEXT_GAP;
                g2.drawLine(dividerX, 0, dividerX, getHeight());

                applyTextHints(g2);
                FontMetrics metrics = getFontMetrics(PoemGutter.this.getFont());
                Columns columns = columns(metrics);
                g2.setColor(Theme.GUTTER_HEADER);
                drawSymbol(g2, SYLLABLE_HEADER, columns.syllables, getHeight());
                drawSymbol(g2, RHYME_HEADER, columns.rhyme + RHYME_LETTER_NUDGE - markWidth(metrics), getHeight());
            }
        };
        return header;
    }

    /**
     * The empty strip above the text. It moves the poem down one line to
     * line up with the header, and makes the corner appear.
     */
    public JComponent createTextHeader() {
        return new JComponent() {
            @Override
            public Dimension getPreferredSize() {
                return new Dimension(0, editor.getLineHeight());
            }

            @Override
            protected void paintComponent(Graphics g) {
                g.setColor(editor.getBackground());
                g.fillRect(0, 0, getWidth(), getHeight());
            }
        };
    }

    /**
     * Right-aligned at x, centred vertically. Noto Sans lacks the musical
     * note, so this falls back to the Dialog font, which has a proper
     * fallback chain, for any symbol the gutter font can't show.
     */
    private void drawSymbol(Graphics2D g2, String symbol, int x, int height) {
        Font font = getFont().canDisplayUpTo(symbol) == -1 ? getFont() : new Font(Font.DIALOG, Font.PLAIN, getFont().getSize());
        g2.setFont(font);
        FontMetrics metrics = g2.getFontMetrics();
        int baseline = (height + metrics.getAscent() - metrics.getDescent()) / 2;
        g2.drawString(symbol, x - metrics.stringWidth(symbol), baseline);
    }
}
