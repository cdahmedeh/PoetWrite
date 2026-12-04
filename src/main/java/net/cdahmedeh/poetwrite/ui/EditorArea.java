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

import net.cdahmedeh.poetwrite.ai.Reading;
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
import org.fife.ui.rtextarea.RUndoManager;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.UndoableEditEvent;
import javax.swing.text.AbstractDocument;
import javax.swing.text.BadLocationException;
import javax.swing.text.Element;
import javax.swing.text.Highlighter;
import javax.swing.text.JTextComponent;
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

    // Where the last typed text ended. The word ending there, with the caret
    // still on it, is being typed: no spelling underline until it's done.
    private int typedUpTo = -1;

    // An edit shown in place, faded, while the wizard has it highlighted
    // (see preview()). Null when none is.
    private Edit preview;
    // The caret and selection before it, to put back.
    private int previewDot, previewMark;
    // Making or taking back a preview: undo doesn't record it, and it doesn't
    // count as typing.
    private boolean quiet;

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
            @Override public void insertUpdate(DocumentEvent e) {
                if (quiet) return;
                stopPrompting();
                typedUpTo = e.getOffset() + e.getLength();
            }
            @Override public void removeUpdate(DocumentEvent e) { if (!quiet) typedUpTo = e.getOffset(); }
            @Override public void changedUpdate(DocumentEvent e) {}
        });
    }

    /**
     * Call after loading a poem's text. Shows the welcome prompt while the
     * editor stays empty, for a new poem (setting the text turned it off),
     * and forgets where typing was: none of the loaded text is being typed.
     */
    /** Undo skips the edits that show and take back previews. */
    @Override
    protected RUndoManager createUndoManager() {
        return new RUndoManager(this) {
            @Override public void undoableEditHappened(UndoableEditEvent e) {
                if (!quiet) super.undoableEditHappened(e);
            }
        };
    }

    public void poemLoaded() {
        clearAnnotations();
        typedUpTo = -1;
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

        // "//" comments: soft and italic, a note in the margin of the poem.
        Style comment = scheme.getStyle(Token.COMMENT_EOL);
        comment.foreground = Theme.SYNTAX_COMMENT;
        comment.font = getFont().deriveFont(Font.ITALIC);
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
            paintSpellingUnderlines(g2);
            if (preview != null) paintPreview(g2);
            if (prompting && getDocument().getLength() == 0 && preview == null) paintPrompt(g2);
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

    /**
     * A dotted line under each misspelled word, like a word processor's but
     * quieter: faint red dots rather than a squiggle. Like the rhyme
     * underlines, only on lines that match their analysis exactly, and not
     * under the word being typed, whose last letter may still be coming.
     */
    private void paintSpellingUnderlines(Graphics2D g2) {
        Rectangle clip = g2.getClipBounds();
        if (clip == null) return;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g2.setColor(Theme.SPELLING_UNDERLINE);
        int ascent = getFontMetrics(getFont()).getAscent();
        int caret = getCaretPosition();

        Element root = getDocument().getDefaultRootElement();
        int first = root.getElementIndex(viewToModel2D(new Point(0, clip.y)));
        int last = root.getElementIndex(viewToModel2D(new Point(0, clip.y + clip.height)));
        for (int line = first; line <= last && line < root.getElementCount(); line++) {
            LineAnalysis info = analysis.findExact(line, lineText(line));
            if (info == null) continue;
            int lineStart = root.getElement(line).getStartOffset();
            for (WordAnalysis word : info.words()) {
                if (!word.misspelled()) continue;
                int start = lineStart + word.start(), end = lineStart + word.end();
                if (caret == end && typedUpTo == end) continue;
                boolean underRhyme = info.hasRhyme() && word.end() > info.rhyme().start();
                try {
                    Rectangle2D from = modelToView2D(start);
                    Rectangle2D to = modelToView2D(end);
                    if (from == null || to == null) continue;
                    int y = (int) Math.round(from.getY()) + ascent + Theme.RHYME_UNDERLINE_GAP
                            + (underRhyme ? Theme.SPELLING_UNDER_RHYME : 0);
                    int endX = (int) Math.round(Math.abs(to.getY() - from.getY()) < 1 ? to.getX() : getWidth() - getMargin().right);
                    for (int x = (int) Math.round(from.getX()); x < endX; x += Theme.SPELLING_DOT_SPACING) {
                        g2.fillRect(x, y, 1, 1);
                    }
                } catch (BadLocationException e) {
                    // The text moved under us; the next paint catches up.
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Previews: an edit shown in place, faded, before it's chosen

    /**
     * Shows an edit in the poem, faded, in place of any shown before. It's
     * really in the document while it shows, so the gutter counts its
     * syllables and the text after it moves down, but undo doesn't record
     * it, and {@link #clearPreview()} puts back exactly what was there.
     *
     * @return whether it could: false if the text it changes has changed
     */
    boolean preview(Edit edit) {
        if (edit != null && edit.equals(preview)) return true;
        clearPreview();
        if (edit == null || !reads(edit)) return false;
        previewDot = getCaret().getDot();
        previewMark = getCaret().getMark();
        if (!quietly(edit.start(), edit.end() - edit.start(), edit.text())) return false;
        preview = edit;
        // The caret stays where it was in the poem.
        int dot = previewDot <= edit.start() ? previewDot : edit.moved(previewDot);
        quiet = true;
        try {
            setCaretPosition(Math.min(dot, getDocument().getLength()));
        } finally {
            quiet = false;
        }
        scrollToPreview();
        repaint();
        return true;
    }

    /** Takes back the edit being shown, if any, putting the poem and caret back as they were. */
    void clearPreview() {
        Edit shown = preview;
        if (shown == null) return;
        preview = null;
        quietly(shown.start(), shown.text().length(), shown.expected());
        int length = getDocument().getLength();
        quiet = true;
        try {
            getCaret().setDot(Math.min(previewMark, length));
            getCaret().moveDot(Math.min(previewDot, length));
        } finally {
            quiet = false;
        }
        repaint();
    }

    /** The edit being shown, or null. */
    Edit previewing() {
        return preview;
    }

    /** The first and last lines of the text being shown, or null. */
    int[] previewLines() {
        Edit shown = preview;
        if (shown == null || shown.text().isEmpty()) return null;
        Element root = getDocument().getDefaultRootElement();
        int first = root.getElementIndex(shown.start());
        // An insertion starting with a line break begins on the next line.
        if (shown.text().startsWith("\n")) first++;
        int last = root.getElementIndex(Math.max(shown.start(), shown.textEnd() - 1));
        return first > last ? null : new int[]{first, last};
    }

    /**
     * Makes an edit for good, as one edit that one undo takes back, with
     * the caret where the edit says. Any preview is taken back first.
     *
     * @return whether it could: false if the text it changes has changed
     */
    boolean apply(Edit edit) {
        clearPreview();
        if (edit == null || !reads(edit)) return false;
        int dot = getCaretPosition();
        beginAtomicEdit();
        try {
            ((AbstractDocument) getDocument()).replace(edit.start(), edit.end() - edit.start(), edit.text(), null);
        } catch (BadLocationException e) {
            return false;
        } finally {
            endAtomicEdit();
        }
        setCaretPosition(Math.min(getDocument().getLength(),
                edit.caret() == Edit.KEEP ? edit.moved(dot) : edit.start() + edit.caret()));
        return true;
    }

    /** The edit being shown, on screen: from its first row to its last. */
    Rectangle previewBounds() {
        Edit shown = preview;
        if (shown == null) return null;
        try {
            Rectangle2D from = modelToView2D(shown.start());
            Rectangle2D to = modelToView2D(shown.textEnd());
            if (from == null || to == null) return null;
            int top = (int) from.getY(), bottom = (int) (to.getY() + to.getHeight());
            return new Rectangle(0, top, getWidth(), Math.max(1, bottom - top));
        } catch (BadLocationException e) {
            return null;
        }
    }

    private boolean reads(Edit edit) {
        try {
            return edit.end() <= getDocument().getLength()
                    && getDocument().getText(edit.start(), edit.end() - edit.start()).equals(edit.expected());
        } catch (BadLocationException e) {
            return false;
        }
    }

    /** Replaces text without undo recording it or it counting as typing. */
    private boolean quietly(int start, int length, String text) {
        quiet = true;
        try {
            ((AbstractDocument) getDocument()).replace(start, length, text, null);
            return true;
        } catch (BadLocationException e) {
            return false;
        } finally {
            quiet = false;
        }
    }

    private void scrollToPreview() {
        Rectangle bounds = previewBounds();
        if (bounds != null) scrollRectToVisible(new Rectangle(0, bounds.y, 1, bounds.height));
    }

    /**
     * Fades the text of the edit being shown: the editor's background laid
     * over it, half see-through, with a faint lavender wash, so it reads as
     * a suggestion and not yet the poem.
     */
    private void paintPreview(Graphics2D g2) {
        Edit shown = preview;
        if (shown.text().isEmpty()) return;
        try {
            Rectangle2D from = modelToView2D(shown.start());
            Rectangle2D to = modelToView2D(shown.textEnd());
            if (from == null || to == null) return;
            int left = getInsets().left, right = getWidth() - getInsets().right;
            int h = (int) Math.ceil(from.getHeight());
            int x0 = (int) from.getX(), y0 = (int) from.getY();
            int x1 = (int) to.getX(), y1 = (int) to.getY();
            List<Rectangle> rows = new ArrayList<>();
            if (Math.abs(y1 - y0) < 1) {
                rows.add(new Rectangle(x0, y0, Math.max(0, x1 - x0), h));
            } else {
                rows.add(new Rectangle(x0, y0, right - x0, h));
                if (y1 > y0 + h) rows.add(new Rectangle(left, y0 + h, right - left, y1 - y0 - h));
                rows.add(new Rectangle(left, y1, Math.max(0, x1 - left), (int) Math.ceil(to.getHeight())));
            }
            Color background = getBackground();
            for (Rectangle r : rows) {
                g2.setColor(new Color(background.getRed(), background.getGreen(), background.getBlue(), Theme.PREVIEW_FADE));
                g2.fill(r);
                g2.setColor(Theme.PREVIEW_WASH);
                g2.fill(r);
            }
        } catch (BadLocationException e) {
            // The text moved under us; the next paint catches up.
        }
    }

    // -------------------------------------------------------------------------
    // Annotations: devices the AI reads in the poem

    // The annotations' highlights, so they can be found and cleared, and
    // which model read them.
    private final List<Object> annotations = new ArrayList<>();
    private String reader;
    private Reading.Finding emphasised;

    /**
     * Marks devices found in the poem: each finding on the words it quotes,
     * drawn by its kind ({@link Theme#annotation}). They stay on their words
     * as the poem is edited. Replaces any shown before.
     *
     * @param reader which model read them, for the hover
     */
    void setAnnotations(List<Reading.Spot> spots, String reader) {
        clearAnnotations();
        this.reader = reader;
        int length = getDocument().getLength();
        for (Reading.Spot spot : spots) {
            if (spot.start() < 0 || spot.end() > length || spot.end() <= spot.start()) continue;
            try {
                annotations.add(getHighlighter().addHighlight(spot.start(), spot.end(), new AnnotationPainter(spot.finding())));
            } catch (BadLocationException e) {
                // Not there any more; leave it out.
            }
        }
        repaint();
    }

    void clearAnnotations() {
        for (Object tag : annotations) getHighlighter().removeHighlight(tag);
        annotations.clear();
        emphasised = null;
        repaint();
    }

    boolean hasAnnotations() {
        return !annotations.isEmpty();
    }

    /** Draws one finding more strongly, and scrolls to it: the one highlighted in the wizard. Null for none. */
    void emphasise(Reading.Finding finding) {
        emphasised = finding;
        for (Object tag : annotations) {
            if (tag instanceof Highlighter.Highlight h && h.getPainter() instanceof AnnotationPainter p && p.finding == finding) {
                try {
                    Rectangle2D at = modelToView2D(h.getStartOffset());
                    if (at != null) scrollRectToVisible(at.getBounds());
                } catch (BadLocationException e) {
                    // Gone; nothing to show.
                }
            }
        }
        repaint();
    }

    /** The findings marked at a point, for the hover. */
    private List<Reading.Finding> annotationsAt(Point point) {
        List<Reading.Finding> out = new ArrayList<>();
        if (annotations.isEmpty()) return out;
        int offset = viewToModel2D(point);
        for (Highlighter.Highlight h : getHighlighter().getHighlights()) {
            if (h.getPainter() instanceof AnnotationPainter p && offset >= h.getStartOffset() && offset < h.getEndOffset()
                    && isOver(point, h.getStartOffset(), h.getEndOffset())) {
                out.add(p.finding);
            }
        }
        return out;
    }

    /**
     * Draws one finding by its kind: a soft wash behind the words, a dashed
     * or dotted line under them, or a thin box around them. Swing paints it
     * behind the text, so the words stay as they are.
     */
    private final class AnnotationPainter implements Highlighter.HighlightPainter {
        final Reading.Finding finding;

        AnnotationPainter(Reading.Finding finding) {
            this.finding = finding;
        }

        @Override
        public void paint(Graphics g, int p0, int p1, Shape bounds, JTextComponent c) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Theme.Annotation look = Theme.annotation(finding.category());
                boolean strong = finding == emphasised;
                int ascent = getFontMetrics(getFont()).getAscent();
                for (Rectangle r : rows(p0, p1)) {
                    switch (look.style()) {
                        case WASH -> {
                            g2.setColor(strong ? look.strong() : look.colour());
                            g2.fillRoundRect(r.x - 1, r.y + 1, r.width + 2, r.height - 2, 6, 6);
                        }
                        case BOX -> {
                            g2.setColor(strong ? look.strong() : look.colour());
                            g2.setStroke(new BasicStroke(strong ? 2f : 1.2f));
                            g2.drawRoundRect(r.x - 2, r.y + 1, r.width + 3, r.height - 3, 6, 6);
                        }
                        case DASHED, DOTTED -> {
                            float[] dash = look.style() == Theme.AnnotationStyle.DASHED ? new float[]{4f, 3f} : new float[]{1.5f, 2.5f};
                            g2.setColor(strong ? look.strong() : look.colour());
                            g2.setStroke(new BasicStroke(strong ? 2.5f : 1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, dash, 0f));
                            int y = r.y + ascent + Theme.RHYME_UNDERLINE_GAP + Theme.ANNOTATION_UNDERLINE_GAP;
                            g2.drawLine(r.x, y, r.x + r.width, y);
                            if (strong) {
                                g2.setColor(look.wash());
                                g2.fillRoundRect(r.x - 1, r.y + 1, r.width + 2, r.height - 2, 6, 6);
                            }
                        }
                    }
                }
            } finally {
                g2.dispose();
            }
        }
    }

    /** The rows a range of text covers on screen, each as a rectangle around its part of the text. */
    private List<Rectangle> rows(int from, int to) {
        List<Rectangle> out = new ArrayList<>();
        try {
            int at = from;
            while (at < to) {
                Rectangle2D start = modelToView2D(at);
                if (start == null) break;
                int rowEnd = javax.swing.text.Utilities.getRowEnd(this, at);
                if (rowEnd < at) break;
                int end = Math.min(to, rowEnd + 1);
                // A row ends with its last character or the newline after it.
                Rectangle2D stop = modelToView2D(end);
                double right = stop != null && Math.abs(stop.getY() - start.getY()) < 1 ? stop.getX()
                        : modelToView2D(Math.max(at, end - 1)).getX() + getFontMetrics(getFont()).charWidth('m');
                out.add(new Rectangle((int) start.getX(), (int) start.getY(), (int) Math.max(1, right - start.getX()),
                        (int) Math.ceil(start.getHeight())));
                at = end;
                // Skip a newline at the end of a row.
                if (at < to && getDocument().getText(at, 1).equals("\n")) at++;
            }
        } catch (BadLocationException e) {
            // The text moved; the next paint catches up.
        }
        return out;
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
        List<Reading.Finding> found = annotationsAt(event.getPoint());
        WordAnalysis word = wordAt(event.getPoint());
        if (word == null && found.isEmpty()) return null;

        Popups popup = new Popups();
        // What the AI read here first: it's why the words are marked.
        if (!found.isEmpty()) {
            for (Reading.Finding f : found) {
                Theme.Annotation look = Theme.annotation(f.category());
                popup.subheading(Strings.READING_POSSIBLE.formatted(f.device()), Popups.coloured("\u25A0", look.strong()))
                        .wrapped(Strings.READING_SAYS, Popups.escape(f.says()))
                        .wrapped(Strings.READING_WORDS, Popups.escape("\u201C" + f.quote() + "\u201D"))
                        .section();
            }
            popup.paragraph(Popups.grey(Popups.escape(Strings.READING_CAVEAT.formatted(reader == null ? "The AI" : reader))));
            if (word == null) return popup.build();
            popup.section().subheading(word.text(), word.partOfSpeech() == null ? null
                    : Popups.grey("<i>" + Popups.escape(word.partOfSpeech()) + "</i>"));
        } else {
            popup.heading(word.text(), word.partOfSpeech() == null ? null : Popups.escape(word.partOfSpeech()));
        }

        // Misspelled: say so first, with where the suggestions are.
        if (word.misspelled()) {
            popup.wrapped(Strings.HOVER_SPELLING, Popups.coloured(Popups.escape(Strings.HOVER_NOT_IN_DICTIONARY),
                    Theme.SPELLING_TEXT)).section();
        }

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
