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

import net.cdahmedeh.poetwrite.analysis.FunctionWords;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.LineAnalysis;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.LineRhyme;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.WordAnalysis;
import net.cdahmedeh.poetwrite.pronunciation.Pronunciation.Source;
import org.fife.ui.rsyntaxtextarea.AbstractTokenMakerFactory;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.Style;
import org.fife.ui.rsyntaxtextarea.SyntaxScheme;
import org.fife.ui.rsyntaxtextarea.Token;
import org.fife.ui.rsyntaxtextarea.TokenMakerFactory;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.Element;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.font.TextAttribute;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The text area, styled the PoetWrite way, with poem syntax highlighting,
 * the rhyming letters of each line underlined in their group's colour, and
 * a popup with a word's pronunciation and syllables when hovering it.
 *
 * RSyntaxTextArea rather than a plain JTextArea: it brings undo/redo, the
 * current-line highlight, the right-click edit menu and the token-based
 * highlighting.
 */
public class EditorArea extends RSyntaxTextArea {

    // RSyntaxTextArea wants a starting size in rows and columns. The real
    // size comes from the window.
    private static final int ROWS = 20;
    private static final int COLUMNS = 60;

    private PoemAnalysis analysis = PoemAnalysis.EMPTY;

    // Whether to show the welcome prompt in the empty editor. On at start and
    // for a new poem; off for good once anything is typed, so erasing it all
    // again doesn't bring it back.
    private boolean prompting = true;

    public EditorArea() {
        super(ROWS, COLUMNS);

        // Font first: setting it later would reset the syntax styles' fonts.
        setFont(Theme.editorFont());
        setForeground(Theme.EDITOR_TEXT);
        setCaretColor(Theme.EDITOR_CARET);
        setCurrentLineHighlightColor(Theme.EDITOR_CURRENT_LINE);
        setMargin(Theme.EDITOR_MARGIN);

        // Wrap at word boundaries, never mid-word.
        setLineWrap(true);
        setWrapStyleWord(true);

        // Code editor features that don't belong in a poem.
        setCodeFoldingEnabled(false);
        setBracketMatchingEnabled(false);
        setAnimateBracketMatching(false);
        setHyperlinksEnabled(false);

        setupSyntaxHighlighting();

        // Plain Swing tooltips, styled in Theme, rather than RSyntaxTextArea's
        // own focusable ones, so they look like the gutter's.
        setUseFocusableTips(false);
        ToolTipManager.sharedInstance().registerComponent(this);

        getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { stopPrompting(); }
            @Override public void removeUpdate(DocumentEvent e) {}
            @Override public void changedUpdate(DocumentEvent e) {}
        });
    }

    /**
     * Shows the welcome prompt while the editor stays empty: for a new poem.
     * Call after setting its text, which turns the prompt off.
     */
    public void promptIfEmpty() {
        prompting = getDocument().getLength() == 0;
        repaint();
    }

    private void stopPrompting() {
        if (prompting) {
            prompting = false;
            repaint();
        }
    }

    private void setupSyntaxHighlighting() {
        AbstractTokenMakerFactory factory = (AbstractTokenMakerFactory) TokenMakerFactory.getDefaultInstance();
        factory.putMapping(PoemTokenMaker.SYNTAX_STYLE, PoemTokenMaker.class.getName());
        setSyntaxEditingStyle(PoemTokenMaker.SYNTAX_STYLE);

        SyntaxScheme scheme = getSyntaxScheme();
        scheme.getStyle(Token.OPERATOR).foreground = Theme.SYNTAX_PUNCTUATION;
        scheme.getStyle(Token.SEPARATOR).foreground = Theme.SYNTAX_BRACKET;
        scheme.getStyle(Token.LITERAL_STRING_DOUBLE_QUOTE).foreground = Theme.SYNTAX_ASIDE;

        // Notes: semibold, and not italic (RSyntaxTextArea's comment default).
        Style note = scheme.getStyle(Token.COMMENT_MULTILINE);
        note.foreground = Theme.SYNTAX_NOTE;
        Map<TextAttribute, Object> attributes = new HashMap<>(getFont().getAttributes());
        attributes.put(TextAttribute.WEIGHT, TextAttribute.WEIGHT_SEMIBOLD);
        attributes.put(TextAttribute.POSTURE, TextAttribute.POSTURE_REGULAR);
        note.font = getFont().deriveFont(attributes);

        repaint();
    }

    /** The latest analysis, for the rhyme underlines. Call on the UI thread. */
    public void setAnalysis(PoemAnalysis analysis) {
        this.analysis = analysis;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            paintRhymeUnderlines(g2);
            if (prompting && getDocument().getLength() == 0) paintPrompt(g2);
        } finally {
            g2.dispose();
        }
    }

    /**
     * The welcome prompt, where the first line would be: faded grey, with
     * the parts between *asterisks* in italics and a pastel accent. It wraps
     * at word boundaries like the text would.
     */
    private void paintPrompt(Graphics2D g2) {
        Rectangle first;
        try {
            first = modelToView2D(0).getBounds();
        } catch (BadLocationException e) {
            return;
        }
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        Font plain = getFont();
        Font italic = plain.deriveFont(Font.ITALIC);
        FontMetrics metrics = g2.getFontMetrics(plain);
        int left = first.x;
        int right = getWidth() - getInsets().right;
        int x = left;
        int baseline = first.y + metrics.getAscent();

        String[] parts = Strings.EDITOR_PROMPT.split("\\*", -1);
        for (int i = 0; i < parts.length; i++) {
            boolean accent = i % 2 == 1;
            Font font = accent ? italic : plain;
            g2.setFont(font);
            g2.setColor(accent ? Theme.EDITOR_PROMPT_ACCENT : Theme.EDITOR_PROMPT);
            FontMetrics fm = g2.getFontMetrics(font);
            // Word by word, keeping the spaces, so a line breaks between words.
            for (String word : parts[i].split("(?<= )")) {
                int width = fm.stringWidth(word);
                if (x + width > right && x > left && !word.isBlank()) {
                    x = left;
                    baseline += getLineHeight();
                    word = word.stripLeading();
                    width = fm.stringWidth(word);
                }
                g2.drawString(word, x, baseline);
                x += width;
            }
        }
    }

    /**
     * Underlines the rhyming letters of each visible line, drawn over the
     * text after it's painted. Only lines whose text matches the analysis
     * exactly get one: while a line is being edited, its underline waits
     * for the next analysis rather than pointing at the wrong letters.
     */
    private void paintRhymeUnderlines(Graphics2D g2) {
        Rectangle clip = g2.getClipBounds();
        if (clip == null) return;

        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setStroke(new BasicStroke(Theme.RHYME_UNDERLINE_THICKNESS, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int ascent = getFontMetrics(getFont()).getAscent();

        Element root = getDocument().getDefaultRootElement();
        int first = root.getElementIndex(viewToModel2D(new Point(0, clip.y)));
        int last = root.getElementIndex(viewToModel2D(new Point(0, clip.y + clip.height)));

        for (int line = first; line <= last && line < root.getElementCount(); line++) {
            LineAnalysis info = analysis.findExact(line, lineText(line));
            if (info == null || !info.hasRhyme()) continue;
            LineRhyme rhyme = info.rhyme();

            int lineStart = root.getElement(line).getStartOffset();
            try {
                Rectangle2D from = modelToView2D(lineStart + rhyme.start());
                Rectangle2D to = modelToView2D(lineStart + rhyme.end());
                if (from == null || to == null) continue;

                double y = from.getY() + ascent + Theme.RHYME_UNDERLINE_GAP;
                // A word too long for the window can break across rows; then
                // the underline runs to the end of the first row.
                double endX = Math.abs(to.getY() - from.getY()) < 1 ? to.getX() : getWidth() - getMargin().right;

                g2.setColor(Theme.rhymeColour(rhyme.letter()));
                g2.draw(new java.awt.geom.Line2D.Double(from.getX(), y, endX, y));
            } catch (BadLocationException e) {
                // The text moved under us; the next paint catches up.
            }
        }
    }

    // -------------------------------------------------------------------------
    // Word hover popup

    /**
     * The popup for the word under the pointer, in groups: what it is and
     * means, its related words ({@link RelatedPopup}), how it sounds, and how
     * the poem uses it.
     * <pre>
     *   dark  adjective
     *
     *   Meaning          1. devoid of or deficient in light...
     *
     *   Similar          dim, gloomy, dusky, darkening
     *   Opposite         light
     *
     *   Pronunciation    DAHRK
     *   Syllables        1 · dark
     *
     *   In This Poem     2 times, lines 1, 2
     * </pre>
     * Part of speech, dictionary form, meaning and related words appear once the
     * dictionary and tagger have loaded, and only when there's something to
     * say: no meanings for "the" or "my", no dictionary form when it's the
     * word itself. A note follows the pronunciation when it's the neural
     * model's guess. Over the underlined rhyming letters, the line's rhyme
     * comes first, as in the gutter ({@link RhymePopup}). Nothing over
     * notes, asides, punctuation or blank space, or while the word's line
     * is being edited.
     */
    @Override
    public String getToolTipText(MouseEvent event) {
        WordAnalysis word = wordAt(event.getPoint());
        if (word == null) return null;

        Popups popup = new Popups().heading(word.text(),
                word.partOfSpeech() == null ? null : Popups.escape(word.partOfSpeech()));

        // Over the underlined letters: how the line rhymes first, as in the gutter.
        LineAnalysis rhyming = rhymeAt(event.getPoint());
        if (rhyming != null) RhymePopup.addRows(popup, rhyming).section();

        // What it means.
        if (word.baseForm() != null) {
            popup.row(Strings.HOVER_DICTIONARY_FORM, Popups.escape(word.baseForm()));
        }
        if (!word.meanings().isEmpty()) {
            popup.wrapped(Strings.HOVER_MEANING, meanings(word));
        }

        // Related words: a group of their own.
        RelatedPopup.addRows(popup, word.related());

        // How it sounds.
        popup.section()
                .row(Strings.HOVER_PRONUNCIATION, Popups.escape(word.respelling()))
                .row(Strings.HOVER_SYLLABLES, word.syllables() + " &nbsp;\u00B7&nbsp; "
                        + Popups.escape(String.join("\u00B7", word.written())));
        if (!word.homophones().isEmpty()) {
            popup.row(Strings.HOVER_HOMOPHONES, Popups.escape(String.join(", ", word.homophones())));
        }
        // Only flag pronunciations that are guesses. Words built from
        // dictionary pieces (possessives, -ness, compounds) are reliable.
        if (word.source() == Source.PREDICTED) {
            popup.wrapped(Strings.HOVER_NOTE, Strings.SOURCE_PREDICTED);
        }

        // How the poem uses it.
        String repeats = repeats(word);
        if (repeats != null) popup.section().row(Strings.HOVER_IN_THIS_POEM, repeats);
        return popup.build();
    }

    // A word repeated this often is worth pointing out.
    private static final int MIN_REPEATS = 2;
    private static final int MAX_REPEAT_LINES = 8;

    /**
     * "3 times: lines 9, 18, 30" when the poem uses the word (or another form
     * of it: "night", "nights") more than once. Not for small words like
     * "the", which every poem repeats.
     */
    private String repeats(WordAnalysis word) {
        if (FunctionWords.contains(word.text())) return null;
        String key = word.key();
        int count = 0;
        List<Integer> lines = new ArrayList<>();
        for (LineAnalysis line : analysis.lines()) {
            boolean here = false;
            for (WordAnalysis other : line.words()) {
                if (other.key().equals(key)) {
                    count++;
                    here = true;
                }
            }
            if (here && line.number() > 0) lines.add(line.number());
        }
        if (count < MIN_REPEATS) return null;
        StringBuilder numbers = new StringBuilder();
        for (int i = 0; i < Math.min(MAX_REPEAT_LINES, lines.size()); i++) {
            numbers.append(i == 0 ? "" : ", ").append(lines.get(i));
        }
        if (lines.size() > MAX_REPEAT_LINES) numbers.append("...");
        return Strings.HOVER_REPEATS.formatted(count, lines.size() == 1 ? Strings.HOVER_LINE : Strings.HOVER_LINES, numbers);
    }

    /** The word's meanings, numbered when there's more than one. */
    private static String meanings(WordAnalysis word) {
        StringBuilder text = new StringBuilder();
        boolean numbered = word.meanings().size() > 1;
        for (int i = 0; i < word.meanings().size(); i++) {
            if (i > 0) text.append("<br>");
            if (numbered) text.append(i + 1).append(". ");
            text.append(Popups.escape(word.meanings().get(i).definition()));
        }
        return text.toString();
    }

    /** Opens the popup just under the hovered word, lined up with its first letter. */
    @Override
    public Point getToolTipLocation(MouseEvent event) {
        Point point = event.getPoint();
        int line = lineAtPoint(point);
        WordAnalysis word = wordAt(point);
        if (line < 0 || word == null) return null;
        try {
            int start = getDocument().getDefaultRootElement().getElement(line).getStartOffset() + word.start();
            Rectangle2D first = modelToView2D(start);
            if (first == null) return null;
            int x = (int) Math.round(first.getX()) - Theme.POPUP_PADDING.left;
            int y = (int) Math.round(first.getY() + first.getHeight() * (1 + Theme.POPUP_ROW_GAP));
            return new Point(x, y);
        } catch (BadLocationException e) {
            return null;
        }
    }

    /**
     * The analysed word under a point, or null. The point has to be over
     * the word's letters, not past the end of the line, and the line has
     * to match its analysis exactly.
     */
    private WordAnalysis wordAt(Point point) {
        int line = lineAtPoint(point);
        if (line < 0) return null;

        LineAnalysis info = analysis.findExact(line, lineText(line));
        if (info == null) return null;

        int lineStart = getDocument().getDefaultRootElement().getElement(line).getStartOffset();
        int column = viewToModel2D(point) - lineStart;
        for (int candidate : new int[]{column, column - 1}) {
            WordAnalysis word = info.wordAt(candidate);
            if (word != null && isOver(point, lineStart + word.start(), lineStart + word.end())) return word;
        }
        return null;
    }

    /** The line whose underlined rhyming letters are under the pointer, or null. */
    private LineAnalysis rhymeAt(Point point) {
        int line = lineAtPoint(point);
        if (line < 0) return null;
        LineAnalysis info = analysis.findExact(line, lineText(line));
        if (info == null || !info.hasRhyme()) return null;
        int lineStart = getDocument().getDefaultRootElement().getElement(line).getStartOffset();
        return isOver(point, lineStart + info.rhyme().start(), lineStart + info.rhyme().end()) ? info : null;
    }

    private int lineAtPoint(Point point) {
        int offset = viewToModel2D(point);
        if (offset < 0) return -1;
        return getDocument().getDefaultRootElement().getElementIndex(offset);
    }

    /** Whether the point is over the text between two offsets on one row. */
    private boolean isOver(Point point, int start, int end) {
        try {
            Rectangle2D from = modelToView2D(start);
            Rectangle2D to = modelToView2D(end);
            if (from == null || to == null) return false;
            boolean sameRow = Math.abs(from.getY() - to.getY()) < 1;
            double right = sameRow ? to.getX() : getWidth();
            return point.y >= from.getY() && point.y < from.getY() + from.getHeight()
                    && point.x >= from.getX() && point.x < right;
        } catch (BadLocationException e) {
            return false;
        }
    }

    /**
     * Adds a bit of space between lines.
     */
    @Override
    public int getLineHeight() {
        return Math.round(super.getLineHeight() * Theme.EDITOR_LINE_SPACING);
    }

    /** The text of one document line, without its line break. */
    public String lineText(int line) {
        var element = getDocument().getDefaultRootElement().getElement(line);
        try {
            int start = element.getStartOffset();
            int end = Math.min(element.getEndOffset(), getDocument().getLength());
            String text = getDocument().getText(start, Math.max(0, end - start));
            return text.endsWith("\n") ? text.substring(0, text.length() - 1) : text;
        } catch (javax.swing.text.BadLocationException e) {
            return "";
        }
    }
}
