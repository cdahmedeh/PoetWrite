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
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.WordAnalysis;
import net.cdahmedeh.poetwrite.analysis.FunctionWords;
import net.cdahmedeh.poetwrite.generate.Extras;
import net.cdahmedeh.poetwrite.generate.Figures;
import net.cdahmedeh.poetwrite.generate.FromPoem;
import net.cdahmedeh.poetwrite.generate.LineGrammar.Mood;
import net.cdahmedeh.poetwrite.generate.LineMaker;
import net.cdahmedeh.poetwrite.generate.LineMaker.Line;
import net.cdahmedeh.poetwrite.generate.LineMaker.Target;
import net.cdahmedeh.poetwrite.generate.Remixer;
import net.cdahmedeh.poetwrite.generate.Remixer.Change;
import net.cdahmedeh.poetwrite.generate.Remixer.Remix;
import net.cdahmedeh.poetwrite.generate.Stanzas;
import net.cdahmedeh.poetwrite.generate.Stanzas.Form;
import net.cdahmedeh.poetwrite.generate.Stanzas.LineSpec;
import net.cdahmedeh.poetwrite.generate.Stanzas.Stanza;
import net.cdahmedeh.poetwrite.generate.Vocabulary;
import net.cdahmedeh.poetwrite.generate.Vocabulary.Source;
import net.cdahmedeh.poetwrite.generate.WordBank;
import net.cdahmedeh.poetwrite.ui.WizardFlow.Choice;
import net.cdahmedeh.poetwrite.ui.WizardFlow.Refresh;

import javax.swing.text.Element;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;

/**
 * The word finder's "generative writing" branch: random lines, stanzas,
 * figures, titles, acrostics, changed lines and lines from the poem's own
 * words ({@link net.cdahmedeh.poetwrite.generate}).
 * <pre>
 *   generative writing ─ a line ─────────── any line, like the line above, rhyming... ─ results
 *                      ├ a stanza ───────── quatrain, ballad, limerick, haiku... ─ results
 *                      ├ a figure of speech  image, simile, kenning... ─ results
 *                      ├ a title ─ results
 *                      ├ an acrostic ─ (type a word) ─ results
 *                      ├ change a line ──── this line, the line above, any line ─ nouns, verbs... ─ results
 *                      └ from this poem ─── in its voice, cut-up, erasure ─ results
 * </pre>
 * Results show in a wide pane, each previewed with how it's built: its
 * sentence shape, syllables, meter, rhyme. Below them, "roll again", and
 * rolls with other words: the evocative list (the default), any word, the
 * poem's words, or words around the poem. The choice of words is kept
 * while PoetWrite runs.
 *
 * Choosing a line puts it on a new line after the caret's (or on the
 * caret's, if it's blank); a stanza goes after a blank line; a figure or a
 * title is typed at the caret; a changed line replaces the line.
 */
final class Generating {

    enum Kind { LINE, STANZA, FIGURE, TITLE, ACROSTIC, REMIX, FROM_POEM }

    /** What kind of line to write. */
    enum Shape { ANY, LIKE_ABOVE, RHYMING, LIKE_AND_RHYMING, ALLITERATING, QUESTION, COMMAND, IMAGE, ADDRESS }

    /** A stanza form, or the stanza above's shape. */
    private record StanzaChoice(String label, List<LineSpec> specs) {}

    /** A line to change. */
    private record RemixLine(LineAnalysis line, int index) {}

    private record AcrosticWord(String word) {}

    /**
     * A result: the lines it writes, and how.
     *
     * @param inline   typed at the caret (a figure, a title) rather than on lines of its own
     * @param stanza   a stanza, after a blank line
     * @param replaces the line it replaces (a changed line), or null
     */
    private record Generated(List<String> lines, boolean inline, boolean stanza, RemixLine replaces) {}

    private static final String ICON = "icons/generate.svg";
    private static final String MORE_ICON = "icons/more.svg";
    private static final String LINE_ICON = "icons/specific-line.svg";
    private static final String STANZA_ICON = "icons/poem.svg";
    private static final String FIGURE_ICON = "icons/associated.svg";
    private static final String TITLE_ICON = "icons/new.svg";
    private static final String ACROSTIC_ICON = "icons/start-like.svg";
    private static final String REMIX_ICON = "icons/opposite.svg";
    private static final String FROM_POEM_ICON = "icons/contains.svg";

    private static final int LINES = 8;
    private static final int STANZAS = 4;
    private static final int FIGURES = 10;
    private static final int TITLES = 10;
    private static final int ACROSTICS = 3;
    private static final int REMIXES = 8;
    // Sounds to alliterate on, one picked for each line.
    private static final String[] SOUNDS = {"S", "B", "M", "L", "W", "F", "G", "D", "K", "P", "R", "T", "H", "SH", "N"};

    // Which words generators draw from: kept while PoetWrite runs.
    private static Source source = Source.EVOCATIVE;

    private final EditorArea editor;
    private final PoemAnalysis analysis;
    private final Worker worker;

    Generating(EditorArea editor, PoemAnalysis analysis, Worker worker) {
        this.editor = editor;
        this.analysis = analysis;
        this.worker = worker;
    }

    /** The first pane's row. */
    static Choice entry(Object value) {
        return Choice.of(Strings.GEN, value).withIcon(ICON).withPreview(about(Strings.GEN, Strings.GEN_ABOUT));
    }

    // -------------------------------------------------------------------------
    // The flow, from the choices after "generative writing"

    boolean hasNext(List<Choice> after) {
        return after.isEmpty() || !(last(after) instanceof Generated);
    }

    boolean searches(List<Choice> after) {
        return after.size() == 1 && last(after) == Kind.ACROSTIC;
    }

    String placeholder(List<Choice> after) {
        return Strings.HINT_ACROSTIC;
    }

    /** Whether the pane after these choices is the results. */
    boolean wide(List<Choice> after) {
        if (after.isEmpty()) return false;
        Object last = last(after);
        return last == Kind.TITLE || last instanceof Shape || last instanceof StanzaChoice || last instanceof Figures.Kind
                || last instanceof AcrosticWord || last instanceof Change || last instanceof FromPoem.Kind;
    }

    void rows(List<Choice> after, String typed, Consumer<List<Choice>> deliver) {
        if (after.isEmpty()) {
            deliver.accept(kindRows());
            return;
        }
        if (wide(after)) {
            results(after, deliver);
            return;
        }
        Object last = last(after);
        if (last == Kind.LINE) deliver.accept(shapeRows());
        else if (last == Kind.STANZA) deliver.accept(formRows());
        else if (last == Kind.FIGURE) deliver.accept(figureRows());
        else if (last == Kind.ACROSTIC) deliver.accept(acrosticRows(typed));
        else if (last == Kind.REMIX) deliver.accept(remixLineRows());
        else if (last instanceof RemixLine line) deliver.accept(changeRows(line));
        else if (last == Kind.FROM_POEM) deliver.accept(fromPoemRows());
        else deliver.accept(List.of());
    }

    /** What a generated row does to the poem: shown faded while highlighted, made when chosen. */
    Edit edit(List<Choice> after) {
        if (after.isEmpty() || !(last(after) instanceof Generated generated)) return null;
        if (generated.replaces() != null) {
            RemixLine line = generated.replaces();
            return Insert.replaceLines(editor, line.index(), line.index(), line.line().text(), generated.lines().get(0));
        }
        if (generated.inline()) return Insert.atCaret(editor, generated.lines().get(0));
        return Insert.lines(editor, generated.lines(), generated.stanza());
    }

    // -------------------------------------------------------------------------
    // Choices

    private static List<Choice> kindRows() {
        return List.of(
                kind(Strings.GEN_LINE, Kind.LINE, LINE_ICON, Strings.GEN_LINE_ABOUT),
                kind(Strings.GEN_STANZA, Kind.STANZA, STANZA_ICON, Strings.GEN_STANZA_ABOUT),
                kind(Strings.GEN_FIGURE, Kind.FIGURE, FIGURE_ICON, Strings.GEN_FIGURE_ABOUT),
                kind(Strings.GEN_TITLE, Kind.TITLE, TITLE_ICON, Strings.GEN_TITLE_ABOUT),
                kind(Strings.GEN_ACROSTIC, Kind.ACROSTIC, ACROSTIC_ICON, Strings.GEN_ACROSTIC_ABOUT),
                kind(Strings.GEN_REMIX, Kind.REMIX, REMIX_ICON, Strings.GEN_REMIX_ABOUT),
                kind(Strings.GEN_FROM_POEM, Kind.FROM_POEM, FROM_POEM_ICON, Strings.GEN_FROM_POEM_ABOUT));
    }

    private static Choice kind(String label, Object value, String icon, String about) {
        return Choice.of(label, value).withIcon(icon).withPreview(about(label, about));
    }

    private List<Choice> shapeRows() {
        LineAnalysis above = lineAbove();
        List<Choice> rows = new ArrayList<>();
        rows.add(option(Strings.GEN_ANY_LINE, Shape.ANY, Strings.GEN_ANY_LINE_ABOUT));
        rows.add(needsAbove(Strings.GEN_LIKE_ABOVE, Shape.LIKE_ABOVE, Strings.GEN_LIKE_ABOVE_ABOUT, above));
        rows.add(needsAbove(Strings.GEN_RHYMING, Shape.RHYMING, Strings.GEN_RHYMING_ABOUT, above));
        rows.add(needsAbove(Strings.GEN_LIKE_RHYMING, Shape.LIKE_AND_RHYMING, Strings.GEN_LIKE_RHYMING_ABOUT, above));
        rows.add(Choice.separator());
        rows.add(option(Strings.GEN_ALLITERATING, Shape.ALLITERATING, Strings.GEN_ALLITERATING_ABOUT));
        rows.add(option(Strings.GEN_QUESTION, Shape.QUESTION, Strings.GEN_QUESTION_ABOUT));
        rows.add(option(Strings.GEN_COMMAND, Shape.COMMAND, Strings.GEN_COMMAND_ABOUT));
        rows.add(option(Strings.GEN_IMAGE, Shape.IMAGE, Strings.GEN_IMAGE_ABOUT));
        rows.add(option(Strings.GEN_ADDRESS, Shape.ADDRESS, Strings.GEN_ADDRESS_ABOUT));
        return rows;
    }

    /** A row that goes by the line above: off, saying why, if there's none. */
    private static Choice needsAbove(String label, Shape shape, String about, LineAnalysis above) {
        if (above == null) {
            return new Choice(label, null, false, false, null, about(label, Strings.GEN_NO_LINE_ABOVE), null);
        }
        String preview = Popups.preview().heading(label).paragraph(Popups.escape(about))
                .wrapped(Strings.PREVIEW_TEXT, Popups.escape(above.text().strip())).fragment();
        return Choice.of(label, shape).withPreview(preview);
    }

    private List<Choice> formRows() {
        List<Choice> rows = new ArrayList<>();
        for (Form form : Form.values()) {
            rows.add(Choice.of(form.label, new StanzaChoice(form.label, form.lines))
                    .withPreview(about(form.label, form.description)));
        }
        rows.add(Choice.separator());
        List<LineSpec> above = stanzaAbove();
        if (above == null) {
            rows.add(new Choice(Strings.GEN_LIKE_STANZA, null, false, false, null,
                    about(Strings.GEN_LIKE_STANZA, Strings.GEN_NO_STANZA_ABOVE), null));
        } else {
            rows.add(Choice.of(Strings.GEN_LIKE_STANZA, new StanzaChoice(Strings.GEN_LIKE_STANZA, above))
                    .withPreview(about(Strings.GEN_LIKE_STANZA, Strings.GEN_LIKE_STANZA_ABOUT)));
        }
        return rows;
    }

    private static List<Choice> figureRows() {
        List<Choice> rows = new ArrayList<>();
        for (Figures.Kind kind : Figures.Kind.values()) rows.add(option(kind.label, kind, kind.description));
        return rows;
    }

    private static List<Choice> acrosticRows(String typed) {
        String word = typed.replaceAll("[^A-Za-z]", "");
        if (word.isEmpty()) return List.of(Choice.status(Strings.GEN_TYPE_A_WORD));
        String label = Strings.GEN_ACROSTIC_ON.formatted(word.toUpperCase());
        return List.of(Choice.of(label, new AcrosticWord(word)).withPreview(about(Strings.GEN_ACROSTIC, Strings.GEN_ACROSTIC_ABOUT)));
    }

    /** This line, the line above, then every line with words. */
    private List<Choice> remixLineRows() {
        List<Choice> rows = new ArrayList<>();
        int caret = editor.getCaretLineNumber();
        LineAnalysis here = lineWithWords(caret);
        LineAnalysis above = nearestLineAbove(caret);
        if (here != null) rows.add(remixLine(Strings.GEN_THIS_LINE, here, caret));
        if (above != null) rows.add(remixLine(Strings.GEN_LINE_ABOVE, above, indexOf(above, caret)));
        if (!rows.isEmpty()) rows.add(Choice.separator());
        Element root = editor.getDocument().getDefaultRootElement();
        for (int i = 0; i < root.getElementCount(); i++) {
            LineAnalysis line = lineWithWords(i);
            if (line != null) rows.add(remixLine(line.number() + "  " + line.text().strip(), line, i));
        }
        if (rows.isEmpty()) rows.add(Choice.status(Strings.WIZARD_NO_LINES));
        return rows;
    }

    private static Choice remixLine(String label, LineAnalysis line, int index) {
        String preview = Popups.preview().heading(Strings.PREVIEW_LINE.formatted(line.number()))
                .wrapped(Strings.PREVIEW_TEXT, Popups.escape(line.text().strip())).fragment();
        return Choice.of(label, new RemixLine(line, index)).withPreview(preview);
    }

    private static List<Choice> changeRows(RemixLine line) {
        List<Remixer.Token> tokens = tokens(line.line());
        List<Choice> rows = new ArrayList<>();
        for (Change change : Change.values()) {
            if (Remixer.canChange(tokens, change)) rows.add(option(change.label, change, change.description));
            else rows.add(new Choice(change.label, null, false, false, null, about(change.label, Strings.GEN_NOTHING_SWAPS), null));
        }
        return rows;
    }

    private List<Choice> fromPoemRows() {
        List<List<FromPoem.Word>> poem = poemWords();
        List<Choice> rows = new ArrayList<>();
        for (FromPoem.Kind kind : FromPoem.Kind.values()) {
            if (FromPoem.enough(kind, poem)) rows.add(option(kind.label, kind, kind.description));
            else rows.add(new Choice(kind.label, null, false, false, null, about(kind.label, Strings.GEN_NOT_ENOUGH), null));
        }
        return rows;
    }

    private static Choice option(String label, Object value, String about) {
        return Choice.of(label, value).withPreview(about(label, about));
    }

    // -------------------------------------------------------------------------
    // Results

    /** Generates on the worker, then the results, then "roll again" and the other words to roll with. */
    private void results(List<Choice> after, Consumer<List<Choice>> deliver) {
        Object kind = after.get(0).value();
        Object last = last(after);
        Source words = source;
        // What the task needs from here, read now on the UI thread.
        LineAnalysis above = lineAbove();
        List<List<FromPoem.Word>> poem = poemWords();
        List<String> poemWords = new ArrayList<>();
        for (List<FromPoem.Word> line : poem) for (FromPoem.Word w : line) poemWords.add(w.text());
        RemixLine remixLine = kind == Kind.REMIX ? (RemixLine) after.get(1).value() : null;

        worker.run(tools -> {
            Worker.WordBanks banks = tools.words().get();
            if (banks.all() == null || banks.evocative() == null || tools.pronouncer() == null) {
                return List.of(Choice.status(tools.tagger() == null ? Strings.GEN_LOADING : Strings.GEN_OFF));
            }
            // Titles lean on the poem's words unless other words were asked for.
            Source chosen = kind == Kind.TITLE && words == Source.EVOCATIVE && !poemWords.isEmpty() ? Source.POEM : words;
            Vocabulary vocabulary = Vocabulary.of(chosen, banks.all(), banks.evocative(), poemWords, tools.lexicon());
            LineMaker maker = new LineMaker(vocabulary, tools.pronouncer());
            Random random = new Random();

            List<Choice> rows = new ArrayList<>();
            if (last instanceof Shape shape) rows.addAll(lineResults(shape, above, maker, random));
            else if (last instanceof StanzaChoice form) rows.addAll(stanzaResults(form, maker, random));
            else if (last instanceof Figures.Kind figure) rows.addAll(figureResults(figure, vocabulary, random));
            else if (last == Kind.TITLE) rows.addAll(titleResults(vocabulary, random));
            else if (last instanceof AcrosticWord word) rows.addAll(acrosticResults(word.word(), maker, random));
            else if (last instanceof Change change) rows.addAll(remixResults(remixLine, change, vocabulary, tools, random));
            else if (last instanceof FromPoem.Kind from) rows.addAll(fromPoemResults(from, poem, random));
            if (rows.isEmpty()) rows.add(Choice.status(Strings.GEN_NOTHING));

            rows.add(Choice.separator());
            rows.add(Choice.of(Strings.GEN_MORE, new Refresh(() -> {})).withIcon(MORE_ICON)
                    .withPreview(about(Strings.GEN_MORE, Strings.GEN_MORE_ABOUT + " " + Strings.GEN_WORDS_NOW.formatted(sourceLabel(words)))));
            if (!(last instanceof FromPoem.Kind)) {
                for (Source other : Source.values()) {
                    if (other == words) continue;
                    if ((other == Source.POEM || other == Source.AROUND_POEM) && poemWords.isEmpty()) continue;
                    rows.add(Choice.of(sourceLabel(other), new Refresh(() -> source = other)).withIcon(MORE_ICON)
                            .withPreview(about(sourceLabel(other), sourceAbout(other))));
                }
            }
            return rows;
        }, deliver);
    }

    private List<Choice> lineResults(Shape shape, LineAnalysis above, LineMaker maker, Random random) {
        Target target = Target.free();
        String rhymesWith = null;
        if (above != null && (shape == Shape.LIKE_ABOVE || shape == Shape.LIKE_AND_RHYMING)) target = like(above, target);
        if (above != null && (shape == Shape.RHYMING || shape == Shape.LIKE_AND_RHYMING)) {
            WordAnalysis end = above.words().get(above.words().size() - 1);
            String rhyme = WordBank.rhyme(end.phonemes());
            if (rhyme != null) {
                target = target.rhyme(rhyme, java.util.Set.of(end.text().toLowerCase()));
                rhymesWith = end.text();
            }
        }
        target = switch (shape) {
            case QUESTION -> target.mood(Mood.QUESTION);
            case COMMAND -> target.mood(Mood.COMMAND);
            case IMAGE -> target.mood(Mood.IMAGE);
            case ADDRESS -> target.mood(Mood.ADDRESS);
            default -> target;
        };

        List<Line> lines;
        if (shape == Shape.ALLITERATING) {
            lines = new ArrayList<>();
            for (int i = 0; i < LINES * 3 && lines.size() < LINES; i++) {
                List<Line> one = maker.make(target.alliterating(SOUNDS[random.nextInt(SOUNDS.length)]), random, 1, 60);
                for (Line line : one) if (lines.stream().noneMatch(l -> l.text().equalsIgnoreCase(line.text()))) lines.add(line);
            }
        } else {
            lines = maker.make(target, random, LINES);
        }
        List<Choice> rows = new ArrayList<>();
        for (Line line : lines) {
            rows.add(Choice.of(line.text(), new Generated(List.of(line.text()), false, false, null))
                    .withPreview(linePreview(line, rhymesWith, shape == Shape.ALLITERATING)));
        }
        return rows;
    }

    /** The line above's length, and its meter if it has one. */
    private static Target like(LineAnalysis above, Target target) {
        if (above.meter() != null && above.meter().name() != null) {
            StringBuilder pattern = new StringBuilder();
            for (boolean stressed : above.meter().stressed()) pattern.append(stressed ? '/' : 'x');
            if (pattern.length() == above.syllables()) return target.meter(pattern.toString(), above.meter().name());
        }
        return target.syllables(above.syllables());
    }

    private List<Choice> stanzaResults(StanzaChoice form, LineMaker maker, Random random) {
        List<Choice> rows = new ArrayList<>();
        for (Stanza stanza : Stanzas.make(form.specs(), maker, random, STANZAS)) {
            List<String> lines = stanza.lines().stream().map(Line::text).toList();
            rows.add(Choice.of(String.join(" / ", lines), new Generated(lines, false, true, null))
                    .withPreview(stanzaPreview(form.label(), stanza)));
        }
        return rows;
    }

    private static List<Choice> figureResults(Figures.Kind kind, Vocabulary vocabulary, Random random) {
        List<Choice> rows = new ArrayList<>();
        for (String figure : Figures.make(kind, vocabulary, random, FIGURES)) {
            rows.add(Choice.of(figure, new Generated(List.of(figure), true, false, null))
                    .withPreview(Popups.preview().heading(figure).paragraph(
                            Popups.grey(Popups.escape(kind.label + ": " + kind.description))).fragment()));
        }
        return rows;
    }

    private static List<Choice> titleResults(Vocabulary vocabulary, Random random) {
        List<Choice> rows = new ArrayList<>();
        for (String title : Extras.titles(vocabulary, random, TITLES)) {
            rows.add(Choice.of(title, new Generated(List.of(title), true, false, null))
                    .withPreview(Popups.preview().heading(title).paragraph(
                            Popups.grey(Popups.escape(Strings.GEN_TITLE_ABOUT))).fragment()));
        }
        return rows;
    }

    private static List<Choice> acrosticResults(String word, LineMaker maker, Random random) {
        List<Choice> rows = new ArrayList<>();
        for (List<String> lines : Extras.acrostics(word, maker, random, ACROSTICS)) {
            Popups preview = Popups.preview().heading(word.toUpperCase());
            StringBuilder html = new StringBuilder();
            for (String line : lines) {
                if (!html.isEmpty()) html.append("<br>");
                html.append("<b>").append(Popups.escape(line.substring(0, 1))).append("</b>").append(Popups.escape(line.substring(1)));
            }
            rows.add(Choice.of(String.join(" / ", lines), new Generated(lines, false, true, null))
                    .withPreview(preview.paragraph(html.toString()).fragment()));
        }
        return rows;
    }

    private static List<Choice> remixResults(RemixLine line, Change change, Vocabulary vocabulary, Worker.Tools tools,
                                             Random random) {
        String text = line.line().text();
        List<Choice> rows = new ArrayList<>();
        for (Remix remix : Remixer.remix(text, tokens(line.line()), change, vocabulary, tools.pronouncer(), random, REMIXES)) {
            String now = Popups.escape(remix.text());
            for (String swapped : remix.to()) now = now.replace(Popups.escape(swapped), "<b>" + Popups.escape(swapped) + "</b>");
            StringBuilder swaps = new StringBuilder();
            for (int i = 0; i < remix.from().size(); i++) {
                if (i > 0) swaps.append(", ");
                swaps.append(Popups.escape(remix.from().get(i))).append(" → ").append(Popups.escape(remix.to().get(i)));
            }
            String preview = Popups.preview().heading(change.label)
                    .wrapped(Strings.PREVIEW_WAS, Popups.escape(text.strip()))
                    .wrapped(Strings.PREVIEW_NOW, now.strip())
                    .section().wrapped(Strings.PREVIEW_SWAPS, swaps.toString()).fragment();
            rows.add(Choice.of(remix.text().strip(), new Generated(List.of(remix.text()), false, false, line)).withPreview(preview));
        }
        return rows;
    }

    private static List<Choice> fromPoemResults(FromPoem.Kind kind, List<List<FromPoem.Word>> poem, Random random) {
        List<Choice> rows = new ArrayList<>();
        for (String line : FromPoem.make(kind, poem, random, LINES)) {
            rows.add(Choice.of(line, new Generated(List.of(line), false, false, null))
                    .withPreview(Popups.preview().heading(kind.label).wrapped(Strings.PREVIEW_TEXT, Popups.escape(line))
                            .paragraph(Popups.grey(Popups.escape(kind.description))).fragment()));
        }
        return rows;
    }

    // -------------------------------------------------------------------------
    // Previews

    /** A made line: the line, its sentence shape, syllables, meter and rhyme. */
    private static String linePreview(Line line, String rhymesWith, boolean alliterating) {
        StringBuilder shape = new StringBuilder();
        for (LineMaker.Word word : line.words()) {
            if (!Character.isLetter(word.text().charAt(0))) {
                shape.append(Popups.escape(word.text()));
                continue;
            }
            if (!shape.isEmpty()) shape.append(" ");
            shape.append(word.tag() == null ? Popups.escape(word.text()) : Popups.grey("<i>" + tagLabel(word.tag()) + "</i>"));
        }
        Popups popup = Popups.preview().heading(line.text())
                .wrapped(Strings.PREVIEW_SHAPE, shape.toString())
                .section()
                .row(Strings.HOVER_SYLLABLES, String.valueOf(line.syllables()));
        if (line.meter() != null && line.meter().name() != null) {
            popup.wrapped(Strings.PREVIEW_METER, Popups.escape(line.meter().marks()) + "<br>" + Popups.escape(line.meter().name()));
        }
        if (rhymesWith != null) popup.row(Strings.PREVIEW_RHYMES_WITH, Popups.escape(rhymesWith));
        if (alliterating) {
            for (LineMaker.Word word : line.words()) {
                if (word.tag() != null) {
                    popup.row(Strings.PREVIEW_ALLITERATES_ON, Popups.escape(word.text().substring(0, 1)) + "-");
                    break;
                }
            }
        }
        return popup.fragment();
    }

    private static String stanzaPreview(String form, Stanza stanza) {
        Popups popup = Popups.preview().heading(form);
        for (int i = 0; i < stanza.lines().size(); i++) {
            Line line = stanza.lines().get(i);
            Character letter = stanza.letters().get(i);
            String label = letter == null ? String.valueOf(line.syllables())
                    : Popups.coloured(String.valueOf(letter), Theme.rhymeColour(String.valueOf(letter))) + " " + line.syllables();
            popup.wrapped(label, Popups.escape(line.text()));
        }
        return popup.fragment();
    }

    /** Parts of speech in plain words. */
    private static String tagLabel(String tag) {
        return switch (tag) {
            case "nn" -> "noun";
            case "nns" -> "nouns";
            case "jj" -> "adjective";
            case "rb" -> "adverb";
            case "vb" -> "verb";
            case "vbz" -> "verb-s";
            case "vbd" -> "past verb";
            case "vbg" -> "verb-ing";
            default -> tag;
        };
    }

    private static String sourceLabel(Source source) {
        return switch (source) {
            case EVOCATIVE -> Strings.GEN_WITH_EVOCATIVE;
            case ANY -> Strings.GEN_WITH_ANY;
            case POEM -> Strings.GEN_WITH_POEM;
            case AROUND_POEM -> Strings.GEN_WITH_AROUND;
        };
    }

    private static String sourceAbout(Source source) {
        return switch (source) {
            case EVOCATIVE -> Strings.GEN_WITH_EVOCATIVE_ABOUT;
            case ANY -> Strings.GEN_WITH_ANY_ABOUT;
            case POEM -> Strings.GEN_WITH_POEM_ABOUT;
            case AROUND_POEM -> Strings.GEN_WITH_AROUND_ABOUT;
        };
    }

    private static String about(String heading, String text) {
        return Popups.preview().heading(heading).paragraph(Popups.escape(text)).fragment();
    }

    // -------------------------------------------------------------------------
    // The poem

    /**
     * The line to go by for "like the line above": the caret's line if it
     * has words (the new line goes after it), else the nearest above.
     */
    private LineAnalysis lineAbove() {
        int caret = editor.getCaretLineNumber();
        LineAnalysis here = lineWithWords(caret);
        return here != null ? here : nearestLineAbove(caret);
    }

    private LineAnalysis nearestLineAbove(int from) {
        for (int i = from - 1; i >= 0; i--) {
            LineAnalysis line = lineWithWords(i);
            if (line != null) return line;
        }
        return null;
    }

    private LineAnalysis lineWithWords(int index) {
        LineAnalysis line = analysis.find(index, editor.lineText(index));
        return line != null && !line.words().isEmpty() ? line : null;
    }

    private int indexOf(LineAnalysis line, int before) {
        for (int i = before - 1; i >= 0; i--) if (lineWithWords(i) == line) return i;
        return before - 1;
    }

    /**
     * The shape of the stanza above (the line above's): each line's length,
     * meter and rhyme letter. Letters are made fresh (A, B...) so the new
     * stanza rhymes in the same pattern with new sounds.
     */
    private List<LineSpec> stanzaAbove() {
        LineAnalysis above = lineAbove();
        if (above == null || above.stanza() == null) return null;
        Map<String, Character> letters = new HashMap<>();
        List<LineSpec> specs = new ArrayList<>();
        for (LineAnalysis line : analysis.lines()) {
            if (line.stanza() == null || line.stanza().number() != above.stanza().number() || line.words().isEmpty()) continue;
            String pattern = null, name = null;
            if (line.meter() != null && line.meter().name() != null && line.meter().stressed().size() == line.syllables()) {
                StringBuilder p = new StringBuilder();
                for (boolean stressed : line.meter().stressed()) p.append(stressed ? '/' : 'x');
                pattern = p.toString();
                name = line.meter().name();
            }
            String key = line.hasRhyme() ? line.rhyme().letter().replaceAll("[^A-Za-z]", "") : "line" + line.number();
            Character letter = letters.computeIfAbsent(key, k -> (char) ('A' + letters.size()));
            specs.add(new LineSpec(line.syllables(), pattern, name, letter, Mood.ANY));
        }
        return specs.isEmpty() ? null : specs;
    }

    /** The poem's lines as words with their parts of speech, for the generators that use only them. */
    private List<List<FromPoem.Word>> poemWords() {
        List<List<FromPoem.Word>> lines = new ArrayList<>();
        for (LineAnalysis line : analysis.lines()) {
            if (line.words().isEmpty()) continue;
            List<FromPoem.Word> words = new ArrayList<>();
            for (WordAnalysis w : line.words()) words.add(new FromPoem.Word(w.text(), w.tag()));
            lines.add(words);
        }
        return lines;
    }

    private static List<Remixer.Token> tokens(LineAnalysis line) {
        List<Remixer.Token> tokens = new ArrayList<>();
        for (WordAnalysis w : line.words()) tokens.add(new Remixer.Token(w.text(), w.start(), w.end(), w.tag()));
        return tokens;
    }

    private static Object last(List<Choice> after) {
        return after.get(after.size() - 1).value();
    }
}
