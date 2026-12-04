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

import net.cdahmedeh.poetwrite.ai.Assistant;
import net.cdahmedeh.poetwrite.ai.Assistant.Suggestion;
import net.cdahmedeh.poetwrite.ai.ChatClient;
import net.cdahmedeh.poetwrite.ai.Checks;
import net.cdahmedeh.poetwrite.ai.Cleanup;
import net.cdahmedeh.poetwrite.ai.Form;
import net.cdahmedeh.poetwrite.ai.PoemShape;
import net.cdahmedeh.poetwrite.ai.Reading;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.LineAnalysis;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.WordAnalysis;
import net.cdahmedeh.poetwrite.poem.Poem;
import net.cdahmedeh.poetwrite.poem.PoemLexer;
import net.cdahmedeh.poetwrite.poem.PoemParser;
import net.cdahmedeh.poetwrite.ui.WizardFlow.Choice;
import net.cdahmedeh.poetwrite.ui.WizardFlow.Refresh;

import javax.swing.*;
import javax.swing.text.Element;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The word finder's "artificial intelligence" branch: Gemma, running on
 * this computer ({@link AiService}), working with PoetWrite's analysis.
 * <pre>
 *   artificial intelligence ─ continue the poem ── next line ───────────────── direction ─ results
 *                           │                    ├ next few lines, stanza, ending ─ how many ─ direction ─ results
 *                           │                    └ (songs) verse, bridge, chorus again
 *                           ├ write a new poem ─── topic ─ form ─ how long ─ mood ─ results
 *                           ├ rewrite a line ──── which line ─ how ─ results
 *                           ├ rewrite a stanza ── which stanza ─ how ─ results
 *                           ├ fix what's out of step ─ which problem ─ results
 *                           ├ a better word ───── how ─ results
 *                           ├ ideas ───────────── topic ─ images, metaphors, first lines... ─ results
 *                           ├ titles ─ results
 *                           ├ ask about the poem ─ question ─ answer
 *                           ├ analyse the poem ── devices, marked in the poem
 *                           └ explain the poem ── subject, themes, tone... as // comments at the top
 * </pre>
 * <b>Loading.</b> The model loads when "artificial intelligence" is chosen,
 * not before: the first pane's preview says so, and the tasks pane says how
 * it's going ("loading Gemma 3 4B... 7 s").
 *
 * <b>Suggestions.</b> Wherever it asks for words (a topic, a mood, a
 * direction, how to rewrite, a question), the pane has a field to type
 * them, a "no preference" row, and suggestions the model writes for this
 * poem, appearing as they're written. Typing filters them, and what's typed
 * is the first row. A typed form is read for what it can tell ("free verse
 * with a chorus, aabb") and the preview says what was understood.
 *
 * <b>Results</b> come in one at a time, as the model writes. Highlighted,
 * a result shows in the poem itself, faded, the one being written growing
 * as it's written; Enter keeps it, Escape discards it. The analysis shows
 * as marks on the poem instead. Each result is previewed with how it
 * measured up and what exactly was asked. Leaving the pane, or the wizard
 * closing for any reason, stops the writing.
 */
final class Assisting {

    enum Task { CONTINUE, NEW_POEM, REWRITE_LINE, REWRITE_STANZA, FIX, WORD, IDEAS, TITLES, ASK, ANALYSE, EXPLAIN, CLEAR_READING, SETUP, SETTINGS }

    enum Next { LINE, LINES, STANZA, ENDING, VERSE, BRIDGE }

    private enum Pane { TASKS, NEXT, LENGTH, DIRECTION, TOPIC, FORM, MOOD, LINES, STANZAS, HOW, PROBLEMS, WORD_HOW, IDEA_TOPIC, IDEA_KIND, QUESTION, RESULTS, DONE }

    /** Words typed or picked: a topic, a mood, a direction. Empty for "no preference". */
    private record Typed(String text) {}

    private record FormChoice(Form form) {}

    private record LineTarget(PoemShape.Line line) {}

    private record StanzaTarget(int index) {}

    private record ProblemChoice(PoemShape.Problem problem) {}

    /** How much to write: so many lines, or so many stanzas. */
    private record Length(int count, boolean stanzas) {}

    /** A device the analysis found, as a row: highlighted, it's drawn more strongly in the poem. */
    private record Seen(Reading.Finding finding) {}

    enum IdeaKind {
        IMAGES("images", "concrete pictures"), METAPHORS("metaphors", "one thing as another"), SIMILES("similes", "comparisons with like or as"),
        OPENINGS("first lines", "lines to start a poem with"), ENDINGS("last lines", "lines to end a poem with"),
        QUESTIONS("questions", "questions a poem could write toward"), WORDS("words", "single words that belong to it");

        final String label, about;

        IdeaKind(String label, String about) {
            this.label = label;
            this.about = about;
        }
    }

    /** What a result does to the poem, worked out into an {@link Edit} when it's shown or chosen. */
    private record Apply(Kind kind, List<String> lines, int first, int last, String expected) {
        enum Kind { LINES, STANZA, REPLACE_LINES, REPLACE_RANGE, AT_CARET, AT_END, TOP_COMMENTS }

        static Apply of(Kind kind, List<String> lines) {
            return new Apply(kind, lines, 0, 0, null);
        }
    }

    /** The row of what's being written: it shows in the poem as it grows, but can't be chosen yet. */
    private record Streaming(Apply apply) implements WizardFlow.Inert {}

    private static final String ICON = "icons/ai.svg";
    private static final String MORE_ICON = "icons/more.svg";
    private static final String LENGTH_ICON = "icons/length.svg";
    private static final Map<Task, String> ICONS = Map.ofEntries(
            Map.entry(Task.CONTINUE, "icons/next-line.svg"), Map.entry(Task.NEW_POEM, "icons/new.svg"),
            Map.entry(Task.REWRITE_LINE, "icons/specific-line.svg"), Map.entry(Task.REWRITE_STANZA, "icons/poem.svg"),
            Map.entry(Task.FIX, "icons/spelling.svg"), Map.entry(Task.WORD, "icons/same-meaning.svg"),
            Map.entry(Task.IDEAS, "icons/generate.svg"), Map.entry(Task.TITLES, "icons/save-as.svg"),
            Map.entry(Task.ASK, "icons/sounds-same.svg"), Map.entry(Task.ANALYSE, "icons/analyse.svg"),
            Map.entry(Task.EXPLAIN, "icons/explain.svg"), Map.entry(Task.CLEAR_READING, "icons/analyse.svg"),
            Map.entry(Task.SETUP, "icons/ai.svg"), Map.entry(Task.SETTINGS, "icons/preferences.svg"));

    // How many of each to write.
    private static final int LINES = 5, LINE_SETS = 3, POEMS = 2, REWRITES = 5, STANZA_REWRITES = 2, FIXES = 4;
    private static final long DELIVER_EVERY_MS = 120;
    private static final int ASKED_PREVIEW = 300;
    private static final int OPTIONS = 12;
    private static final int MAX_LINES = 24, MAX_STANZAS = 12;

    private final EditorArea editor;
    private final PoemAnalysis analysis;
    private final Worker worker;
    private final AiService ai;
    private final Runnable close;
    private AtomicBoolean running;

    // The tasks pane, to show how loading goes.
    private Consumer<List<Choice>> tasksDeliver;
    private Timer loadingTicks;
    private final Runnable aiChanged = () -> SwingUtilities.invokeLater(this::tasksChanged);
    private boolean listening;

    // Suggestions asked of the model, by pane and what they're for.
    private final Map<String, Offer> offers = new HashMap<>();

    // The analysis being shown, until kept or discarded.
    private boolean readingPending;

    Assisting(EditorArea editor, PoemAnalysis analysis, Worker worker, AiService ai, Runnable close) {
        this.editor = editor;
        this.analysis = analysis;
        this.worker = worker;
        this.ai = ai;
        this.close = close;
    }

    /** The first pane's row, with what Enter will do: load the model, or set it up. */
    static Choice entry(Object value, String status) {
        Popups preview = Popups.preview().heading(Strings.AI).paragraph(Popups.escape(Strings.AI_ABOUT));
        if (status != null) preview.paragraph(Popups.coloured(Popups.escape(status), Theme.WIZARD_STATUS_ACCENT));
        return Choice.of(Strings.AI, value).withIcon(ICON).withPreview(preview.fragment());
    }

    /** What choosing "artificial intelligence" will do, as the model stands now. */
    String status() {
        if (!ai.available()) return Strings.AI_SET_UP_FIRST;
        if (ai.ready()) return Strings.AI_IS_LOADED.formatted(model());
        if (ai.loading()) return Strings.AI_IS_LOADING.formatted(model());
        return Strings.AI_PRESS_TO_LOAD.formatted(model());
    }

    // -------------------------------------------------------------------------
    // The flow

    private Pane next(List<Choice> after) {
        if (after.isEmpty()) return Pane.TASKS;
        Object last = last(after);
        if (last instanceof Apply || last instanceof Seen || last == Task.SETUP || last == Task.SETTINGS
                || last == Task.CLEAR_READING) {
            return Pane.DONE;
        }
        if (!(after.get(0).value() instanceof Task task)) return Pane.DONE;
        int n = after.size();
        return switch (task) {
            case CONTINUE -> {
                if (n == 1) yield Pane.NEXT;
                Next next = (Next) after.get(1).value();
                boolean sized = next == Next.LINES || next == Next.STANZA || next == Next.ENDING;
                if (n == 2) yield sized ? Pane.LENGTH : Pane.DIRECTION;
                if (n == 3) yield sized ? Pane.DIRECTION : Pane.RESULTS;
                yield Pane.RESULTS;
            }
            case NEW_POEM -> {
                if (n == 1) yield Pane.TOPIC;
                if (n == 2) yield Pane.FORM;
                boolean fixed = ((FormChoice) after.get(2).value()).form().fixedLength();
                if (n == 3) yield fixed ? Pane.MOOD : Pane.LENGTH;
                if (n == 4) yield fixed ? Pane.RESULTS : Pane.MOOD;
                yield Pane.RESULTS;
            }
            case REWRITE_LINE -> n == 1 ? Pane.LINES : n == 2 ? Pane.HOW : Pane.RESULTS;
            case REWRITE_STANZA -> n == 1 ? Pane.STANZAS : n == 2 ? Pane.HOW : Pane.RESULTS;
            case FIX -> n == 1 ? Pane.PROBLEMS : Pane.RESULTS;
            case WORD -> n == 1 ? Pane.WORD_HOW : Pane.RESULTS;
            case IDEAS -> n == 1 ? Pane.IDEA_TOPIC : n == 2 ? Pane.IDEA_KIND : Pane.RESULTS;
            case TITLES, ANALYSE, EXPLAIN -> Pane.RESULTS;
            case ASK -> n == 1 ? Pane.QUESTION : Pane.RESULTS;
            default -> Pane.DONE;
        };
    }

    boolean hasNext(List<Choice> after) {
        return next(after) != Pane.DONE;
    }

    boolean searches(List<Choice> after) {
        return switch (next(after)) {
            case DIRECTION, TOPIC, FORM, MOOD, HOW, WORD_HOW, IDEA_TOPIC, QUESTION, LENGTH -> true;
            default -> false;
        };
    }

    String placeholder(List<Choice> after) {
        return switch (next(after)) {
            case DIRECTION -> Strings.HINT_DIRECTION;
            case TOPIC -> Strings.HINT_TOPIC;
            case FORM -> Strings.HINT_FORM;
            case MOOD -> Strings.HINT_MOOD;
            case HOW -> Strings.HINT_HOW;
            case WORD_HOW -> Strings.HINT_WORD_HOW;
            case IDEA_TOPIC -> Strings.HINT_IDEA_TOPIC;
            case QUESTION -> Strings.HINT_QUESTION;
            case LENGTH -> Strings.HINT_LENGTH;
            default -> Strings.WIZARD_PLACEHOLDER;
        };
    }

    boolean wide(List<Choice> after) {
        return next(after) == Pane.RESULTS;
    }

    void rows(List<Choice> after, String typed, Consumer<List<Choice>> deliver) {
        switch (next(after)) {
            case TASKS -> {
                tasksDeliver = deliver;
                listen();
                ai.load();
                deliver.accept(taskRows());
            }
            case NEXT -> deliver.accept(nextRows());
            case LENGTH -> deliver.accept(lengthRows(after, typed));
            case DIRECTION -> offer("direction", Strings.AI_KEEP_GOING, "", directionAsk(), shape().text(), typed, deliver);
            case TOPIC -> offer("topic", Strings.AI_SURPRISE, "", topicAsk(), null, typed, deliver);
            case FORM -> deliver.accept(formRows(typed));
            case MOOD -> {
                String topic = ((Typed) after.get(1).value()).text();
                offer("mood:" + topic, Strings.AI_ANY_MOOD, "", moodAsk(topic), null, typed, deliver);
            }
            case LINES -> deliver.accept(lineRows());
            case STANZAS -> deliver.accept(stanzaRows());
            case HOW -> {
                String target = howTarget(after);
                offer("how:" + target, Strings.AI_MAKE_BETTER, "", howAsk(target), shape().text(), typed, deliver);
            }
            case PROBLEMS -> deliver.accept(problemRows());
            case WORD_HOW -> {
                CaretWord word = caretWord();
                String key = word == null ? "" : word.text() + " in " + word.line();
                offer("word:" + key, Strings.AI_WORD, "", wordAsk(word), shape().text(), typed, deliver);
            }
            case IDEA_TOPIC -> {
                boolean poem = !shape().isEmpty();
                offer("ideas", poem ? Strings.AI_THIS_POEM : Strings.AI_SURPRISE, poem ? Strings.AI_THIS_POEM : "",
                        ideaTopicAsk(poem), poem ? shape().text() : null, typed, deliver);
            }
            case IDEA_KIND -> deliver.accept(ideaKindRows());
            case QUESTION -> offer("question", Strings.AI_DEFAULT_QUESTION, Strings.AI_DEFAULT_QUESTION, questionAsk(),
                    shape().text(), typed, deliver);
            case RESULTS -> results(after, deliver);
            default -> deliver.accept(List.of());
        }
    }

    /** What a row does to the poem: shown faded while it's highlighted, made when it's chosen. */
    Edit edit(List<Choice> after) {
        if (after.isEmpty()) return null;
        Object last = last(after);
        if (last instanceof Apply apply) return editFor(apply);
        if (last instanceof Streaming streaming && streaming.apply() != null) return editFor(streaming.apply());
        return null;
    }

    private Edit editFor(Apply apply) {
        String text = String.join("\n", apply.lines());
        return switch (apply.kind()) {
            case LINES -> Insert.lines(editor, apply.lines(), false);
            case STANZA -> Insert.lines(editor, apply.lines(), true);
            case REPLACE_LINES -> Insert.replaceLines(editor, apply.first(), apply.last(), apply.expected(), text);
            case REPLACE_RANGE -> Insert.replace(editor, apply.first(), apply.last(), apply.expected(), apply.lines().get(0));
            case AT_CARET -> Insert.atCaret(editor, apply.lines().get(0));
            case AT_END -> Insert.atEnd(editor, text);
            case TOP_COMMENTS -> Insert.commentsAtTop(editor, apply.lines());
        };
    }

    /** A row highlighted: a device found shows more strongly in the poem. */
    void highlighted(List<Choice> after) {
        if (!readingPending && !editor.hasAnnotations()) return;
        Object last = after.isEmpty() ? null : last(after);
        editor.emphasise(last instanceof Seen seen ? seen.finding() : null);
    }

    /** The footer hint for a highlighted row, or null for the wizard's own. */
    String hint(List<Choice> after) {
        if (!after.isEmpty() && last(after) instanceof Seen) return Strings.WIZARD_HINT_KEEP;
        return null;
    }

    void finish(List<Choice> after) {
        stop();
        Object last = last(after);
        if (last == Task.SETUP || last == Task.SETTINGS) {
            SwingUtilities.invokeLater(() -> PreferencesWindow.show(editor, ai));
        } else if (last == Task.CLEAR_READING) {
            editor.clearAnnotations();
        } else if (last instanceof Seen) {
            readingPending = false;         // kept
            editor.emphasise(null);
        }
    }

    /** Going back from a pane: stops its writing, and an analysis not kept goes. */
    void paneClosed() {
        stop();
        stopOffers();
        if (readingPending) {
            readingPending = false;
            editor.clearAnnotations();
        }
    }

    /** The wizard has gone, for whatever reason: stop everything. What the analysis found so far stays. */
    void closed() {
        stop();
        for (Offer offer : offers.values()) offer.cancelled.set(true);
        if (loadingTicks != null) loadingTicks.stop();
        if (listening) ai.removeListener(aiChanged);
        listening = false;
        readingPending = false;
        editor.emphasise(null);
    }

    /** Stops whatever is being written. */
    void stop() {
        AtomicBoolean r = running;
        if (r != null) r.set(true);
        running = null;
    }

    // -------------------------------------------------------------------------
    // Tasks, and how loading goes

    private void listen() {
        if (listening) return;
        listening = true;
        ai.addListener(aiChanged);
        loadingTicks = new Timer(1000, e -> tasksChanged());
        loadingTicks.start();
    }

    private void tasksChanged() {
        if (tasksDeliver != null) tasksDeliver.accept(taskRows());
        if (loadingTicks != null && !ai.loading()) loadingTicks.stop();
    }

    private List<Choice> taskRows() {
        boolean available = ai.available();
        boolean empty = shape().isEmpty();
        List<Choice> rows = new ArrayList<>();
        if (!available) {
            rows.add(Choice.of(Strings.AI_SET_UP, Task.SETUP).withIcon(ICON).withPreview(about(Strings.AI_SET_UP, Strings.AI_SET_UP_ABOUT)));
            rows.add(Choice.separator());
        } else {
            Choice status = statusRow();
            if (status != null) rows.add(status);
        }
        rows.add(task(Strings.AI_CONTINUE, Task.CONTINUE, Strings.AI_CONTINUE_ABOUT, available && !empty, Strings.AI_EMPTY_POEM));
        rows.add(task(Strings.AI_NEW_POEM, Task.NEW_POEM, Strings.AI_NEW_POEM_ABOUT, available, null));
        rows.add(task(Strings.AI_REWRITE_LINE, Task.REWRITE_LINE, Strings.AI_REWRITE_LINE_ABOUT, available && !empty, Strings.AI_EMPTY_POEM));
        rows.add(task(Strings.AI_REWRITE_STANZA, Task.REWRITE_STANZA, Strings.AI_REWRITE_STANZA_ABOUT, available && !empty, Strings.AI_EMPTY_POEM));
        rows.add(task(Strings.AI_FIX, Task.FIX, Strings.AI_FIX_ABOUT, available && !shape().problems().isEmpty(), Strings.AI_NOTHING_TO_FIX));
        rows.add(task(Strings.AI_WORD, Task.WORD, Strings.AI_WORD_ABOUT, available && caretWord() != null, Strings.AI_NO_WORD));
        rows.add(task(Strings.AI_IDEAS, Task.IDEAS, Strings.AI_IDEAS_ABOUT, available, null));
        rows.add(task(Strings.AI_TITLES, Task.TITLES, Strings.AI_TITLES_ABOUT, available && !empty, Strings.AI_EMPTY_POEM));
        rows.add(task(Strings.AI_ASK, Task.ASK, Strings.AI_ASK_ABOUT, available && !empty, Strings.AI_EMPTY_POEM));
        rows.add(Choice.separator());
        rows.add(task(Strings.AI_ANALYSE, Task.ANALYSE, Strings.AI_ANALYSE_ABOUT, available && !empty, Strings.AI_EMPTY_POEM));
        rows.add(task(Strings.AI_EXPLAIN, Task.EXPLAIN, Strings.AI_EXPLAIN_ABOUT, available && !empty, Strings.AI_EMPTY_POEM));
        if (editor.hasAnnotations() && !readingPending) {
            rows.add(task(Strings.AI_CLEAR_READING, Task.CLEAR_READING, Strings.AI_CLEAR_READING_ABOUT, true, null));
        }
        rows.add(Choice.separator());
        rows.add(Choice.of(Strings.AI_SETTINGS, Task.SETTINGS).withIcon(ICONS.get(Task.SETTINGS))
                .withPreview(about(Strings.AI_SETTINGS, Strings.AI_SETTINGS_ABOUT)));
        return rows;
    }

    /** A line saying how the model is: loading (and for how long), ready, or what went wrong. */
    private Choice statusRow() {
        String label, about;
        if (ai.loading()) {
            label = Strings.AI_LOADING_ROW.formatted(ai.loadingMillis() / 1000);
            about = Strings.AI_IS_LOADING.formatted(model()) + " " + Strings.AI_LOADING_ABOUT;
        } else if (ai.ready()) {
            label = Strings.AI_READY_ROW;
            about = Strings.AI_IS_LOADED.formatted(model());
        } else if (ai.problem() != null) {
            label = Strings.AI_PROBLEM_ROW;
            about = ai.problem();
        } else {
            return null;
        }
        return new Choice(label, ICON, false, false, null, about(label, about), null);
    }

    private Choice task(String label, Task task, String about, boolean enabled, String why) {
        String icon = ICONS.get(task);
        if (enabled) return Choice.of(label, task).withIcon(icon).withPreview(about(label, about));
        String reason = !ai.available() ? Strings.AI_NOT_SET_UP : why;
        return new Choice(label, icon, false, false, null, Popups.preview().heading(label).paragraph(Popups.escape(about))
                .paragraph(Popups.grey(Popups.escape(reason == null ? "" : reason))).fragment(), null);
    }

    // -------------------------------------------------------------------------
    // Choices

    private List<Choice> nextRows() {
        PoemShape shape = shape();
        List<Choice> rows = new ArrayList<>();
        rows.add(option(Strings.AI_NEXT_LINE, Next.LINE, describeNextLine(shape)));
        rows.add(option(Strings.AI_NEXT_LINES, Next.LINES, Strings.AI_NEXT_LINES_ABOUT));
        rows.add(option(Strings.AI_NEXT_STANZA, Next.STANZA, Form.describeLines(shape.nextStanza(shape.stanzas().size()))));
        rows.add(option(Strings.AI_ENDING, Next.ENDING, Form.describeLines(shape.nextStanza(shape.stanzas().size()))));
        if (shape.songLike()) {
            rows.add(Choice.separator());
            rows.add(option(Strings.AI_NEW_VERSE, Next.VERSE, Form.describeLines(verseForm(shape))));
            rows.add(option(Strings.AI_BRIDGE, Next.BRIDGE, Form.describeLines(bridgeForm(shape))));
            PoemShape.Stanza chorus = shape.chorus();
            if (chorus != null) {
                List<String> lines = new ArrayList<>();
                lines.add("[" + chorus.title() + "]");
                for (PoemShape.Line l : chorus.lines()) lines.add(l.text().strip());
                rows.add(Choice.of(Strings.AI_CHORUS_AGAIN, Apply.of(Apply.Kind.STANZA, lines))
                        .withPreview(Popups.preview().heading(Strings.AI_CHORUS_AGAIN).paragraph(Popups.escape(Strings.AI_CHORUS_AGAIN_ABOUT))
                                .paragraph(html(lines)).fragment()));
            }
        }
        return rows;
    }

    private String describeNextLine(PoemShape shape) {
        PoemShape.Expect e = expectHere(shape);
        StringBuilder s = new StringBuilder();
        if (e.syllables() > 0) s.append("About ").append(e.syllables()).append(" syllables");
        if (e.meter() != null) s.append(s.isEmpty() ? "In " : ", in ").append(e.meter());
        if (e.rhymesWith() != null) s.append(s.isEmpty() ? "R" : ", r").append("hyming with “").append(e.rhymesWith()).append("”");
        return s.isEmpty() ? "Free: no set length or rhyme." : s + ".";
    }

    /** How much to write: lines or stanzas going on, or a new poem's length. */
    private List<Choice> lengthRows(List<Choice> after, String typed) {
        List<Choice> rows = new ArrayList<>();
        Task task = (Task) after.get(0).value();
        Length mine = parseLength(typed, task == Task.CONTINUE && after.get(1).value() == Next.LINES);
        if (mine != null) rows.add(lengthChoice(Strings.AI_TYPED.formatted(typed.strip()), mine, null, Strings.AI_YOUR_WORDS));
        if (task == Task.CONTINUE) {
            Next next = (Next) after.get(1).value();
            if (next == Next.LINES) {
                for (int n : new int[]{2, 3, 4, 6, 8}) rows.add(lengthChoice(Strings.AI_LINES_COUNT.formatted(n), new Length(n, false), null, Strings.AI_LENGTH_ABOUT));
            } else {
                rows.add(lengthChoice(Strings.AI_ONE_STANZA, new Length(1, true), null, Strings.AI_LENGTH_ABOUT));
                int most = next == Next.ENDING ? 2 : 3;
                for (int n = 2; n <= most; n++) rows.add(lengthChoice(Strings.AI_STANZAS_COUNT.formatted(n), new Length(n, true), null, Strings.AI_LENGTH_ABOUT));
            }
        } else {
            Form form = ((FormChoice) after.get(2).value()).form();
            int usual = Math.max(1, form.stanzaCount()), lines = Math.max(1, form.stanzaLines());
            boolean song = form.sections().stream().anyMatch(s -> s.title() != null && s.title().toLowerCase(Locale.ROOT).contains("chorus"));
            int unit = song ? 2 : 1;      // a song's verse comes with its chorus
            int[] counts = {Math.max(1, usual / unit - 1), usual / unit, usual / unit + 2};
            String[] names = {Strings.AI_SHORT, Strings.AI_AS_FORM, Strings.AI_LONG};
            for (int i = 0; i < 3; i++) {
                int stanzas = Math.max(1, counts[i]) * unit;
                String detail = Strings.AI_LENGTH_DETAIL.formatted(stanzas, stanzas * lines);
                rows.add(lengthChoice(names[i], new Length(Math.max(1, counts[i]), true), detail, Strings.AI_LENGTH_ABOUT));
            }
        }
        return rows;
    }

    private static Choice lengthChoice(String label, Length length, String detail, String about) {
        Choice c = Choice.of(label, length).withIcon(LENGTH_ICON).withPreview(about(label, detail == null ? about : detail + ". " + about));
        return detail == null ? c : c.withDetail(detail.replaceAll(",.*", ""));
    }

    private static final Pattern NUMBER = Pattern.compile("(\\d{1,2})\\s*(stanzas?|verses?|lines?)?");

    /** "6 lines", "4 stanzas", or a number alone: lines if lines are being asked for, else stanzas. */
    private static Length parseLength(String typed, boolean linesByDefault) {
        Matcher m = NUMBER.matcher(typed.strip().toLowerCase(Locale.ROOT));
        if (!m.find()) return null;
        int n = Integer.parseInt(m.group(1));
        boolean stanzas = m.group(2) == null ? !linesByDefault : !m.group(2).startsWith("line");
        n = Math.max(1, Math.min(n, stanzas ? MAX_STANZAS : MAX_LINES));
        return new Length(n, stanzas);
    }

    private static List<Choice> formRows(String typed) {
        List<Choice> rows = new ArrayList<>();
        String t = typed.strip();
        if (!t.isEmpty()) {
            Form form = Form.parse(t);
            rows.add(Choice.of(Strings.AI_TYPED.formatted(t), new FormChoice(form)).withPreview(Popups.preview().heading(t)
                    .wrapped(Strings.AI_UNDERSTOOD, Popups.escape(form.summary())).fragment()));
            rows.add(Choice.separator());
        }
        for (Form form : Form.PRESETS) {
            rows.add(Choice.of(form.name(), new FormChoice(form)).withPreview(Popups.preview().heading(form.name())
                    .paragraph(Popups.escape(form.summary()))
                    .paragraph(Popups.grey(Popups.escape(form.extra() == null ? "" : form.extra()))).fragment()));
        }
        return rows;
    }

    private List<Choice> lineRows() {
        PoemShape shape = shape();
        List<Choice> rows = new ArrayList<>();
        int caret = editor.getCaretLineNumber();
        PoemShape.Line here = null, above = null;
        for (PoemShape.Line l : shape.lines()) {
            if (l.index() == caret) here = l;
            if (l.index() < caret) above = l;
        }
        if (here != null) rows.add(lineChoice(Strings.AI_THIS_LINE, here));
        if (above != null) rows.add(lineChoice(Strings.AI_LINE_ABOVE, above));
        if (!rows.isEmpty()) rows.add(Choice.separator());
        for (PoemShape.Line l : shape.lines()) rows.add(lineChoice(l.number() + "  " + l.text().strip(), l));
        return rows;
    }

    private static Choice lineChoice(String label, PoemShape.Line line) {
        return Choice.of(label, new LineTarget(line)).withPreview(Popups.preview().heading(Strings.PREVIEW_LINE.formatted(line.number()))
                .wrapped(Strings.PREVIEW_TEXT, Popups.escape(line.text().strip())).fragment());
    }

    private List<Choice> stanzaRows() {
        PoemShape shape = shape();
        List<Choice> rows = new ArrayList<>();
        int caret = editor.getCaretLineNumber();
        for (int i = 0; i < shape.stanzas().size(); i++) {
            PoemShape.Stanza s = shape.stanzas().get(i);
            boolean here = s.lines().stream().anyMatch(l -> l.index() == caret);
            String label = (here ? Strings.AI_THIS_STANZA + ": " : Strings.AI_STANZA.formatted(i + 1) + ": ") + s.lines().get(0).text().strip();
            Choice c = Choice.of(label, new StanzaTarget(i)).withPreview(Popups.preview()
                    .heading(s.title() != null ? s.title() : Strings.AI_STANZA.formatted(i + 1)).paragraph(html(lines(s))).fragment());
            if (here) rows.add(0, c);
            else rows.add(c);
        }
        return rows;
    }

    private List<Choice> problemRows() {
        List<Choice> rows = new ArrayList<>();
        for (PoemShape.Problem p : shape().problems()) {
            rows.add(Choice.of(p.says(), new ProblemChoice(p)).withPreview(Popups.preview().heading(Strings.PREVIEW_LINE.formatted(p.line().number()))
                    .wrapped(Strings.PREVIEW_TEXT, Popups.escape(p.line().text().strip()))
                    .paragraph(Popups.grey(Popups.escape(p.says()))).fragment()));
        }
        return rows;
    }

    private static List<Choice> ideaKindRows() {
        List<Choice> rows = new ArrayList<>();
        for (IdeaKind kind : IdeaKind.values()) rows.add(option(kind.label, kind, kind.about));
        return rows;
    }

    private static Choice option(String label, Object value, String about) {
        return Choice.of(label, value).withPreview(about(label, about));
    }

    // -------------------------------------------------------------------------
    // Suggestions from the model

    /**
     * Suggestions for one pane, asked of the model once and shown as they're
     * written. The pane can be typed in meanwhile: each keystroke shows the
     * same list again, filtered, with what's typed first.
     */
    private final class Offer {
        final List<String> items = new CopyOnWriteArrayList<>();
        final AtomicBoolean cancelled = new AtomicBoolean();
        volatile boolean done;
        volatile String problem;
        // The latest pane asking, and what was typed there.
        Consumer<List<Choice>> deliver;
        String typed = "";
        String first, firstValue;

        void show() {
            if (deliver != null && !cancelled.get()) deliver.accept(rows());
        }

        List<Choice> rows() {
            List<Choice> rows = new ArrayList<>();
            String t = typed.strip();
            if (!t.isEmpty()) rows.add(Choice.of(Strings.AI_TYPED.formatted(t), new Typed(t)).withPreview(about(t, Strings.AI_YOUR_WORDS)));
            boolean firstMatches = t.isEmpty() || first.toLowerCase(Locale.ROOT).contains(t.toLowerCase(Locale.ROOT));
            Choice none = Choice.of(first, new Typed(firstValue)).withPreview(about(first, firstValue.isEmpty() ? Strings.AI_LEAVE_TO_IT : firstValue));
            List<Choice> matching = new ArrayList<>(), rest = new ArrayList<>();
            (firstMatches ? matching : rest).add(none);
            for (String item : items) {
                Choice c = Choice.of(item, new Typed(item)).withPreview(Popups.preview().heading(item)
                        .paragraph(Popups.grey(Popups.escape(Strings.AI_SUGGESTED_BY.formatted(model())))).fragment());
                if (!t.isEmpty() && item.toLowerCase(Locale.ROOT).contains(t.toLowerCase(Locale.ROOT))) matching.add(c);
                else rest.add(c);
            }
            rows.addAll(matching);
            if (!rows.isEmpty() && !rest.isEmpty()) rows.add(Choice.separator());
            rows.addAll(rest);
            if (problem != null) {
                rows.add(Choice.status(Strings.AI_FAILED.formatted(problem)));
            } else if (!done) {
                rows.add(new Choice(ai.loading() ? Strings.AI_WAITING + "…" : Strings.AI_SUGGESTING, null, false, false, null, null, null));
            } else {
                rows.add(Choice.separator());
                rows.add(Choice.of(Strings.AI_SUGGEST_OTHERS, new Refresh(this::again)).withIcon(MORE_ICON)
                        .withPreview(about(Strings.AI_SUGGEST_OTHERS, Strings.AI_SUGGEST_OTHERS_ABOUT)));
            }
            return rows;
        }

        Runnable again = () -> { };

        void again() {
            again.run();
        }
    }

    /**
     * Shows a pane of suggestions: what's typed, a "no preference" row,
     * then what the model suggests, asked once per pane and subject.
     *
     * @param first      the "no preference" row's label
     * @param firstValue what it sends: "" for nothing
     * @param ask        what to ask the model for
     * @param poem       the poem, if the suggestions are about it
     */
    private void offer(String key, String first, String firstValue, String ask, String poem, String typed,
                       Consumer<List<Choice>> deliver) {
        Offer offer = offers.get(key);
        if (offer == null) {
            Offer fresh = new Offer();
            fresh.first = first;
            fresh.firstValue = firstValue;
            fresh.again = () -> {
                fresh.cancelled.set(true);
                offers.remove(key);
            };
            offers.put(key, fresh);
            ask(fresh, ask, poem);
            offer = fresh;
        }
        offer.deliver = deliver;
        offer.typed = typed;
        deliver.accept(offer.rows());
    }

    /** Stops the suggestions still being written; asked for again, they start afresh. */
    private void stopOffers() {
        offers.values().removeIf(offer -> {
            if (offer.done) return false;
            offer.cancelled.set(true);
            return true;
        });
    }

    private void ask(Offer offer, String ask, String poem) {
        if (!ai.available()) {
            offer.done = true;
            return;
        }
        ai.run(() -> {
            if (offer.cancelled.get()) return;
            try {
                ChatClient chat = ai.client(s -> SwingUtilities.invokeLater(offer::show), offer.cancelled::get);
                Assistant assistant = new Assistant(chat, null, new Random());
                // Items appear as each line is finished.
                List<String> seen = new ArrayList<>();
                List<String> all = assistant.options(ask, poem, OPTIONS, soFar -> {
                    List<String> lines = soFar.lines().toList();
                    boolean changed = false;
                    for (int i = 0; i < lines.size() - 1; i++) {
                        for (String item : Cleanup.items(lines.get(i), 1)) {
                            if (!seen.contains(item.toLowerCase(Locale.ROOT)) && offer.items.size() < OPTIONS) {
                                seen.add(item.toLowerCase(Locale.ROOT));
                                offer.items.add(item);
                                changed = true;
                            }
                        }
                    }
                    if (changed) SwingUtilities.invokeLater(offer::show);
                }, offer.cancelled::get);
                for (String item : all) {
                    if (!seen.contains(item.toLowerCase(Locale.ROOT)) && offer.items.size() < OPTIONS) {
                        seen.add(item.toLowerCase(Locale.ROOT));
                        offer.items.add(item);
                    }
                }
            } catch (IOException | RuntimeException e) {
                offer.problem = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            offer.done = true;
            SwingUtilities.invokeLater(offer::show);
        });
    }

    private static String topicAsk() {
        LocalDateTime now = LocalDateTime.now();
        String month = now.getMonth().toString().charAt(0) + now.getMonth().toString().substring(1).toLowerCase(Locale.ROOT);
        int hour = now.getHour();
        String time = hour < 5 ? "late at night" : hour < 12 ? "morning" : hour < 18 ? "afternoon" : hour < 22 ? "evening" : "night";
        return "Suggest 10 topics for a new poem. Make them small, concrete and specific: a moment, an object, a place or a "
                + "person, the kind a real poet would choose. Vary them: some tender, some strange, some funny, some sad. "
                + "It's " + month + ", " + time + ": let one or two belong to that.";
    }

    private static String moodAsk(String topic) {
        String about = topic.isBlank() ? "a poem" : "a poem about “" + topic + "”";
        return "Suggest 10 moods or tones " + about + " could take, from the expected to the surprising. One to three words each.";
    }

    private static String directionAsk() {
        return "Suggest 8 directions the next lines of this poem could take, specific to this poem: a turn, an image, a person, "
                + "a memory, a change of tone. Each a short instruction, like “turn to the empty chair”.";
    }

    private String howTarget(List<Choice> after) {
        Object target = after.get(1).value();
        if (target instanceof LineTarget line) return "line: “" + line.line().text().strip() + "”";
        if (target instanceof StanzaTarget stanza && stanza.index() < shape().stanzas().size()) {
            return "stanza: “" + String.join(" / ", lines(shape().stanzas().get(stanza.index()))) + "”";
        }
        return "";
    }

    private static String howAsk(String target) {
        return "Suggest 8 ways to rewrite this " + target + ". Specific to it: a sharper verb, a concrete image, a different "
                + "angle, a cut. Each a short instruction, like “end on the image of the door”.";
    }

    private static String wordAsk(CaretWord word) {
        if (word == null) return "Suggest 8 kinds of word a poet might want instead of a dull one.";
        return "The poet wants another word for “" + word.text() + "” in the line “" + word.line().strip()
                + "”. Suggest 8 short directions for the new word, like “a sharper verb” or “something about light”.";
    }

    private static String ideaTopicAsk(boolean poem) {
        return poem ? "Suggest 8 subjects to gather images and ideas about, drawn from this poem or close to it."
                : "Suggest 8 subjects to gather images and ideas about for a new poem: specific and fresh.";
    }

    private static String questionAsk() {
        return "Suggest 8 questions the poet might ask a thoughtful reader about this poem, specific to it.";
    }

    // -------------------------------------------------------------------------
    // Results

    private final class Results {
        final Consumer<List<Choice>> deliver;
        final AtomicBoolean cancelled;
        final List<Choice> done = new ArrayList<>();
        volatile String status = Strings.AI_THINKING;
        volatile String writing = "";
        volatile boolean finished;
        // What the text written so far would put in the poem, to show it
        // there as it grows; null for results that aren't text for the poem.
        volatile Function<String, Apply> live;
        long lastDelivery;
        final boolean more;

        Results(Consumer<List<Choice>> deliver, AtomicBoolean cancelled, boolean more) {
            this.deliver = deliver;
            this.cancelled = cancelled;
            this.more = more;
        }

        void add(Choice choice) {
            synchronized (done) {
                if (done.stream().anyMatch(c -> c.label().equalsIgnoreCase(choice.label()))) return;
                done.add(choice);
            }
            show(true);
        }

        void writing(String status, String soFar) {
            this.status = status;
            this.writing = soFar;
            show(false);
        }

        void finish() {
            finished = true;
            show(true);
        }

        void failed(String why) {
            synchronized (done) { done.add(Choice.status(Strings.AI_FAILED.formatted(why))); }
            finish();
        }

        void show(boolean now) {
            long time = System.currentTimeMillis();
            if (!now && time - lastDelivery < DELIVER_EVERY_MS) return;
            lastDelivery = time;
            List<Choice> rows;
            synchronized (done) { rows = new ArrayList<>(done); }
            if (!finished) {
                String last = lastLine(writing);
                String doing = writing.isEmpty() && ai.loading() ? Strings.AI_WAITING : status;
                String label = doing + (last.isEmpty() ? "..." : ": " + last);
                String preview = Popups.preview().heading(doing).paragraph(writing.isBlank() ? "..." : html(writing.strip().lines().toList())).fragment();
                Apply partial = null;
                Function<String, Apply> map = live;
                if (map != null && !writing.isBlank()) {
                    // The assistant notes when it's checking rhymes: not part of the poem.
                    String text = writing;
                    int note = text.indexOf("\n\n(checking");
                    if (note >= 0) text = text.substring(0, note);
                    partial = map.apply(text);
                    if (partial != null && partial.lines().stream().allMatch(String::isBlank)) partial = null;
                }
                rows.add(new Choice(label, null, true, true, partial == null ? WizardFlow.INERT : new Streaming(partial), preview, null));
            } else {
                if (rows.isEmpty()) rows.add(Choice.status(Strings.GEN_NOTHING));
                if (more) {
                    rows.add(Choice.separator());
                    rows.add(Choice.of(Strings.AI_MORE, new Refresh(() -> { })).withIcon(MORE_ICON).withPreview(about(Strings.AI_MORE, Strings.AI_MORE_ABOUT)));
                }
            }
            if (cancelled.get()) return;
            SwingUtilities.invokeLater(() -> {
                if (!cancelled.get()) deliver.accept(rows);
            });
        }
    }

    private void results(List<Choice> after, Consumer<List<Choice>> deliver) {
        stop();
        // The model does one thing at a time: suggestions still being written would hold this up.
        stopOffers();
        AtomicBoolean cancelled = new AtomicBoolean();
        running = cancelled;
        Task task = (Task) after.get(0).value();
        boolean more = task != Task.ANALYSE && task != Task.EXPLAIN && task != Task.ASK;
        Results results = new Results(deliver, cancelled, more);
        results.show(true);

        // Everything from the poem, read now, on the UI thread.
        PoemShape shape = shape();
        Job job = new Job(task, after, shape, expectHere(shape), caretWord(), poemText(shape), poemOnly(editor.getText()),
                caretPlace(shape));

        // The pronouncer, dictionary and word banks come from the worker (which
        // builds the banks the first time); the model is asked on the AI thread.
        worker.run(tools -> new Tooling(tools, tools.words().get()), tooling -> ai.run(() -> {
            if (cancelled.get()) return;
            try {
                ChatClient chat = ai.client(s -> results.writing(s, ""), cancelled::get);
                Worker.Tools tools = tooling.tools();
                Checks checks = new Checks(tools.pronouncer(), tools.lexicon(), tooling.banks().evocative(), tooling.banks().all());
                run(job, new Assistant(chat, checks, new Random()), results);
            } catch (IOException | RuntimeException e) {
                if (!cancelled.get()) results.failed(e.getMessage() == null ? e.toString() : e.getMessage());
            }
        }));
    }

    private record Tooling(Worker.Tools tools, Worker.WordBanks banks) {}

    /**
     * What a task needs from the poem, read on the UI thread before the model
     * is asked.
     *
     * @param text  the document with "//" comment lines blanked, to place
     *              what the analysis quotes
     * @param place which stanza the caret is in, and how many of its lines
     *              come before the caret: where "the next few lines" go
     */
    private record Job(Task task, List<Choice> after, PoemShape shape, PoemShape.Expect expect, CaretWord word, String poem,
                       String text, int[] place) {}

    private void run(Job job, Assistant assistant, Results results) throws IOException {
        AtomicBoolean cancelled = results.cancelled;
        List<Choice> after = job.after();
        PoemShape shape = job.shape();
        switch (job.task()) {
            case CONTINUE -> {
                Next next = (Next) after.get(1).value();
                Length length = after.size() > 2 && after.get(2).value() instanceof Length l ? l : null;
                String direction = ((Typed) last(after)).text();
                switch (next) {
                    case LINE -> {
                        results.live = t -> Apply.of(Apply.Kind.LINES, List.of(Cleanup.line(t)));
                        for (int i = 0; i < LINES && !cancelled.get(); i++) {
                            int n = i + 1;
                            Suggestion s = assistant.nextLine(shape, job.expect(), direction, t -> results.writing(Strings.AI_WRITING.formatted(n, LINES), t), cancelled::get);
                            if (!s.isEmpty() && s.score() > -40) results.add(suggestion(s, Apply.of(Apply.Kind.LINES, s.lines())));
                        }
                    }
                    case LINES -> {
                        int count = length == null ? 4 : length.count();
                        PoemShape.Continuation c = shape.nextLines(job.place()[0], job.place()[1], count);
                        results.live = t -> Apply.of(Apply.Kind.LINES, flatten(t));
                        for (int i = 0; i < LINE_SETS && !cancelled.get(); i++) {
                            int n = i + 1;
                            Suggestion s = assistant.lines(shape, c, direction, t -> results.writing(Strings.AI_WRITING.formatted(n, LINE_SETS), t), cancelled::get);
                            if (!s.isEmpty()) results.add(suggestion(s, Apply.of(Apply.Kind.LINES, s.lines())));
                        }
                    }
                    default -> {
                        List<Form.Line> form = switch (next) {
                            case VERSE -> verseForm(shape);
                            case BRIDGE -> bridgeForm(shape);
                            default -> shape.nextStanza(shape.stanzas().size());
                        };
                        String what = switch (next) {
                            case ENDING -> "a final stanza that brings the poem to a close, so it feels finished";
                            case VERSE -> "a new verse that carries the song's story forward";
                            case BRIDGE -> "a bridge: a short section that changes the angle or the feeling before the last chorus";
                            default -> "the next stanza";
                        };
                        int stanzas = length == null ? 1 : length.count();
                        if (stanzas > 1) what = next == Next.ENDING ? "the closing stanzas, which bring the poem to an end" : "the next stanzas";
                        String label = next == Next.VERSE ? "[Verse " + (verses(shape) + 1) + "]" : next == Next.BRIDGE ? "[Bridge]" : null;
                        int count = Math.max(1, 3 - stanzas);
                        results.live = t -> Apply.of(Apply.Kind.STANZA, withLabel(label, stanzasOf(t)));
                        for (int i = 0; i < count && !cancelled.get(); i++) {
                            int n = i + 1;
                            Suggestion s = stanzas > 1
                                    ? assistant.stanzas(shape, form, stanzas, what, direction, t -> results.writing(Strings.AI_WRITING.formatted(n, count), t), cancelled::get)
                                    : assistant.stanza(shape, form, what, label, direction, t -> results.writing(Strings.AI_WRITING.formatted(n, count), t), cancelled::get);
                            if (!s.isEmpty()) results.add(suggestion(s, Apply.of(Apply.Kind.STANZA, s.lines())));
                        }
                    }
                }
            }
            case NEW_POEM -> {
                String topic = ((Typed) after.get(1).value()).text();
                Form form = ((FormChoice) after.get(2).value()).form();
                if (after.size() > 3 && after.get(3).value() instanceof Length length) {
                    int stanzas = length.stanzas() ? length.count()
                            : (int) Math.ceil(length.count() / (double) Math.max(1, form.stanzaLines()));
                    form = form.withStanzas(stanzas);
                }
                String mood = ((Typed) last(after)).text();
                int count = form.lineCount() > 24 ? 1 : POEMS;
                results.live = t -> {
                    List<String> lines = new ArrayList<>();
                    String title = Cleanup.title(t);
                    if (title != null) lines.add("[" + title.replace("]", ")") + "]");
                    List<String> body = stanzasOf(t);
                    lines.addAll(body);
                    return Apply.of(Apply.Kind.STANZA, lines);
                };
                for (int i = 0; i < count && !cancelled.get(); i++) {
                    int n = i + 1;
                    Suggestion s = assistant.newPoem(topic, form, mood, t -> results.writing(Strings.AI_WRITING.formatted(n, count), t), cancelled::get);
                    if (s.isEmpty()) continue;
                    List<String> lines = new ArrayList<>();
                    if (s.title() != null) lines.add("[" + s.title().replace("]", ")") + "]");
                    lines.addAll(s.lines());
                    results.add(suggestion(s, Apply.of(Apply.Kind.STANZA, lines)));
                }
            }
            case REWRITE_LINE -> {
                PoemShape.Line line = ((LineTarget) after.get(1).value()).line();
                String how = ((Typed) after.get(2).value()).text();
                PoemShape.Expect keep = keepOf(shape, line);
                results.live = t -> new Apply(Apply.Kind.REPLACE_LINES, List.of(Cleanup.line(t)), line.index(), line.index(), line.text());
                for (int i = 0; i < REWRITES && !cancelled.get(); i++) {
                    int n = i + 1;
                    Suggestion s = assistant.rewriteLine(shape, line, keep, how, t -> results.writing(Strings.AI_WRITING.formatted(n, REWRITES), t), cancelled::get);
                    if (!s.isEmpty() && s.score() > -40) {
                        results.add(suggestion(s, new Apply(Apply.Kind.REPLACE_LINES, s.lines(), line.index(), line.index(), line.text())));
                    }
                }
            }
            case REWRITE_STANZA -> {
                int index = ((StanzaTarget) after.get(1).value()).index();
                String how = ((Typed) after.get(2).value()).text();
                PoemShape.Stanza stanza = shape.stanzas().get(index);
                PoemShape.Line first = stanza.lines().get(0), lastLine = stanza.lines().get(stanza.lines().size() - 1);
                results.live = t -> new Apply(Apply.Kind.REPLACE_LINES, stanzasOf(t).stream().filter(l -> !l.startsWith("[")).toList(),
                        first.index(), lastLine.index(), first.text());
                for (int i = 0; i < STANZA_REWRITES && !cancelled.get(); i++) {
                    int n = i + 1;
                    Suggestion s = assistant.rewriteStanza(shape, stanza, index + 1, how,
                            t -> results.writing(Strings.AI_WRITING.formatted(n, STANZA_REWRITES), t), cancelled::get);
                    if (s.isEmpty()) continue;
                    List<String> lines = s.lines().stream().filter(l -> !l.startsWith("[")).toList();
                    results.add(suggestion(s, new Apply(Apply.Kind.REPLACE_LINES, lines, first.index(), lastLine.index(), first.text())));
                }
            }
            case FIX -> {
                PoemShape.Problem problem = ((ProblemChoice) after.get(1).value()).problem();
                String how = problem.fix().rhymesWith() != null ? "make it rhyme" : problem.fix().meter() != null && problem.says().contains("meter")
                        ? "make it scan as " + problem.fix().meter() : "make it about " + problem.fix().syllables() + " syllables long";
                PoemShape.Line line = problem.line();
                results.live = t -> new Apply(Apply.Kind.REPLACE_LINES, List.of(Cleanup.line(t)), line.index(), line.index(), line.text());
                for (int i = 0; i < FIXES && !cancelled.get(); i++) {
                    int n = i + 1;
                    Suggestion s = assistant.rewriteLine(shape, line, problem.fix(), how,
                            t -> results.writing(Strings.AI_WRITING.formatted(n, FIXES), t), cancelled::get);
                    if (!s.isEmpty() && s.score() > -40) {
                        results.add(suggestion(s, new Apply(Apply.Kind.REPLACE_LINES, s.lines(), line.index(), line.index(), line.text())));
                    }
                }
            }
            case WORD -> {
                CaretWord word = job.word();
                String how = ((Typed) after.get(1).value()).text();
                for (Assistant.Word w : assistant.words(job.poem(), word.line(), word.text(), how, t -> results.writing(Strings.AI_THINKING, t), cancelled::get)) {
                    String line = word.line();
                    String preview = Popups.preview().heading(w.text())
                            .wrapped(Strings.PREVIEW_TEXT, Popups.escape(line.substring(0, word.column())) + "<b>" + Popups.escape(w.text()) + "</b>"
                                    + Popups.escape(line.substring(word.column() + word.text().length())))
                            .row(Strings.HOVER_SYLLABLES, String.valueOf(w.syllables())).fragment();
                    results.add(Choice.of(w.text(), new Apply(Apply.Kind.REPLACE_RANGE, List.of(w.text()), word.start(), word.end(), word.text()))
                            .withDetail(String.valueOf(w.syllables())).withPreview(preview));
                }
            }
            case IDEAS -> {
                String topic = ((Typed) after.get(1).value()).text();
                IdeaKind kind = (IdeaKind) after.get(2).value();
                boolean aboutPoem = topic.isEmpty() || topic.equals(Strings.AI_THIS_POEM);
                String subject = aboutPoem ? "the subject of the poem above" : topic;
                boolean asLine = kind == IdeaKind.OPENINGS || kind == IdeaKind.ENDINGS;
                for (String idea : assistant.ideas(subject, kind.label, aboutPoem ? job.poem() : null, t -> results.writing(Strings.AI_THINKING, t), cancelled::get)) {
                    results.add(Choice.of(idea, Apply.of(asLine ? Apply.Kind.LINES : Apply.Kind.AT_CARET, List.of(idea)))
                            .withPreview(Popups.preview().heading(idea).paragraph(Popups.grey(Popups.escape(kind.label + " about " + subject))).fragment()));
                }
            }
            case TITLES -> {
                for (String title : assistant.titles(job.poem(), t -> results.writing(Strings.AI_THINKING, t), cancelled::get)) {
                    results.add(Choice.of(title, Apply.of(Apply.Kind.AT_CARET, List.of(title))).withPreview(about(title, Strings.AI_TITLES_ABOUT)));
                }
            }
            case ASK -> {
                String question = ((Typed) after.get(1).value()).text();
                if (question.isBlank()) question = Strings.AI_DEFAULT_QUESTION;
                String asked = question;
                results.live = t -> Apply.of(Apply.Kind.AT_END, notes(asked, Cleanup.prose(t)));
                String answer = assistant.answer(job.poem(), question, t -> results.writing(Strings.AI_THINKING, t), cancelled::get);
                String preview = Popups.preview().heading(question).paragraph(html(answer.lines().toList()))
                        .paragraph(Popups.grey(Popups.escape(Strings.AI_LOCAL.formatted(model())))).fragment();
                results.add(Choice.of(Strings.AI_KEEP_NOTE, Apply.of(Apply.Kind.AT_END, notes(question, answer))).withPreview(preview));
            }
            case EXPLAIN -> {
                String header = Strings.AI_EXPLAIN_HEADER.formatted(model());
                results.live = t -> Apply.of(Apply.Kind.TOP_COMMENTS, withHeader(header, Reading.explanation(t)));
                String reply = assistant.explain(job.poem(), t -> results.writing(Strings.AI_READING, t), cancelled::get);
                List<String> lines = Reading.explanation(reply);
                if (!lines.isEmpty()) {
                    Popups preview = Popups.preview().heading(Strings.AI_EXPLAIN);
                    for (String l : lines) {
                        int colon = l.indexOf(':');
                        preview.wrapped(l.substring(0, colon), Popups.escape(l.substring(colon + 1).strip()));
                    }
                    preview.paragraph(Popups.grey(Popups.escape(Strings.READING_CAVEAT.formatted(model()))));
                    results.add(Choice.of(Strings.AI_EXPLAIN, Apply.of(Apply.Kind.TOP_COMMENTS, withHeader(header, lines)))
                            .withIcon(ICONS.get(Task.EXPLAIN)).withPreview(preview.fragment()));
                }
            }
            case ANALYSE -> analyse(job, assistant, results);
            default -> { }
        }
        results.finish();
    }

    /**
     * The analysis: the devices the model finds, marked in the poem as they
     * come and listed as rows. Highlighting a row draws its mark more
     * strongly; Enter keeps the marks, Escape takes them off.
     */
    private void analyse(Job job, Assistant assistant, Results results) throws IOException {
        int[] shown = {0};
        String reply = assistant.analyse(job.poem(), t -> {
            results.writing(Strings.AI_READING, t);
            placeReading(job, results, t, false, shown);
        }, results.cancelled::get);
        placeReading(job, results, reply, true, shown);
        if (shown[0] == 0) results.add(Choice.status(Strings.AI_READ_NOTHING));
    }

    /** Marks what's been found so far in the poem, and lists it, if there's more than last time. */
    private void placeReading(Job job, Results results, String soFar, boolean complete, int[] shown) {
        List<Reading.Spot> spots = Reading.place(job.text(), Reading.parse(soFar, complete));
        if (spots.size() <= shown[0]) return;
        shown[0] = spots.size();
        SwingUtilities.invokeLater(() -> {
            if (results.cancelled.get()) return;
            readingPending = true;
            editor.setAnnotations(spots, model());
        });
        for (Reading.Spot spot : spots) results.add(seenRow(spot.finding()));
    }

    private Choice seenRow(Reading.Finding f) {
        Theme.Annotation look = Theme.annotation(f.category());
        String preview = Popups.preview().heading(Strings.READING_POSSIBLE.formatted(f.device()))
                .wrapped(Strings.READING_SAYS, Popups.escape(f.says()))
                .wrapped(Strings.READING_WORDS, Popups.coloured(Popups.escape("“" + f.quote() + "”"), look.strong()))
                .paragraph(Popups.grey(Popups.escape(Strings.READING_CAVEAT.formatted(model())))).fragment();
        return Choice.of(f.device() + ": " + f.quote(), new Seen(f)).withPreview(preview);
    }

    private Choice suggestion(Suggestion s, Apply apply) {
        List<String> verse = s.lines().stream().filter(l -> !l.isBlank() && !l.startsWith("[")).toList();
        String label = s.title() != null ? s.title() + ": " + String.join(" / ", verse) : String.join(" / ", verse);
        String mark = s.notes().stream().anyMatch(n -> n.endsWith("✗")) ? "✗"
                : s.notes().stream().anyMatch(n -> n.endsWith("~")) ? "~" : "✓";
        Popups preview = Popups.preview().heading(s.title() != null ? s.title() : verse.isEmpty() ? "" : verse.get(0));
        preview.paragraph(html(s.lines()));
        if (!s.notes().isEmpty()) preview.section().wrapped(Strings.AI_CHECKED, Popups.escape(String.join("\n", s.notes())).replace("\n", "<br>"));
        String asked = s.asked().length() > ASKED_PREVIEW ? s.asked().substring(0, ASKED_PREVIEW) + "..." : s.asked();
        preview.section().wrapped(Strings.AI_ASKED, Popups.grey(Popups.escape(asked).replace("\n", "<br>")));
        preview.paragraph(Popups.grey(Popups.escape(Strings.AI_LOCAL.formatted(model()))));
        return Choice.of(label, apply).withDetail(mark).withPreview(preview.fragment());
    }

    private String model() {
        return switch (ai.settings().backend()) {
            case OLLAMA -> ai.settings().ollamaModel();
            case CUSTOM -> ai.settings().customModel().isBlank() ? "the model" : ai.settings().customModel();
            default -> "Gemma 3 4B";
        };
    }

    /** An answer kept as [notes] at the end of the poem. */
    private List<String> notes(String question, String answer) {
        List<String> notes = new ArrayList<>();
        notes.add("[" + model() + " on “" + question.replace("]", ")") + "”]");
        for (String paragraph : answer.split("\n")) {
            if (!paragraph.isBlank()) notes.add("[" + paragraph.strip().replace("[", "(").replace("]", ")") + "]");
        }
        return notes;
    }

    private static List<String> withHeader(String header, List<String> lines) {
        List<String> out = new ArrayList<>();
        out.add(header);
        out.addAll(lines);
        return out;
    }

    private static List<String> withLabel(String label, List<String> lines) {
        if (label == null) return lines;
        List<String> out = new ArrayList<>();
        out.add(label);
        out.addAll(lines);
        return out;
    }

    /** Stanzas written so far, as lines with a blank line between stanzas. */
    private static List<String> stanzasOf(String text) {
        List<String> out = new ArrayList<>();
        for (List<String> stanza : Cleanup.stanzas(text)) {
            if (!out.isEmpty()) out.add("");
            out.addAll(stanza);
        }
        return out;
    }

    /** Lines written so far, without the blank lines between them. */
    private static List<String> flatten(String text) {
        List<String> out = new ArrayList<>();
        for (List<String> stanza : Cleanup.stanzas(text)) {
            for (String l : stanza) if (!l.startsWith("[")) out.add(l);
        }
        return out;
    }

    // -------------------------------------------------------------------------
    // The poem

    private PoemShape shape;

    private PoemShape shape() {
        if (shape == null) shape = PoemShape.of(analysis);
        return shape;
    }

    /**
     * What a line at the caret should be like: going by the lines above it
     * in its stanza, or, below the poem's last stanza, like the poem's usual
     * lines (with no rhyme to keep).
     */
    private PoemShape.Expect expectHere(PoemShape shape) {
        if (shape.isEmpty()) return PoemShape.Expect.free();
        int[] place = caretPlace(shape);
        if (place[2] == 1) return new PoemShape.Expect(shape.typicalSyllables(), null, List.of(), null, shape.meter());
        return shape.nextLine(place[0], place[1]);
    }

    /**
     * Where the caret is in the poem's stanzas: the stanza it's in or after,
     * how many of its lines are at or above the caret, and 1 if it's in a
     * gap after that stanza (a new stanza would start there).
     */
    private int[] caretPlace(PoemShape shape) {
        int caret = editor.getCaretLineNumber();
        int at = -1, before = 0;
        boolean gap = false;
        for (int i = 0; i < shape.stanzas().size(); i++) {
            List<PoemShape.Line> lines = shape.stanzas().get(i).lines();
            int firstIndex = lines.get(0).index(), lastIndex = lines.get(lines.size() - 1).index();
            if (firstIndex <= caret) {
                at = i;
                gap = caret > lastIndex + 1;
                before = (int) lines.stream().filter(l -> l.index() <= caret).count();
            }
        }
        if (at < 0) at = 0;
        return new int[]{at, before, gap ? 1 : 0};
    }

    private static PoemShape.Expect keepOf(PoemShape shape, PoemShape.Line line) {
        for (PoemShape.Stanza s : shape.stanzas()) {
            if (!s.lines().contains(line)) continue;
            for (PoemShape.Line other : s.lines()) {
                if (other != line && line.rhyme() != ' ' && other.rhyme() == line.rhyme()) {
                    return new PoemShape.Expect(line.syllables(), other.endWord(), other.endPhonemes(), other, line.meter());
                }
            }
        }
        return new PoemShape.Expect(line.syllables(), null, List.of(), null, line.meter());
    }

    /** The shape of the song's verses: its last "Verse" section, or the usual stanza. */
    private static List<Form.Line> verseForm(PoemShape shape) {
        for (int i = shape.stanzas().size() - 1; i >= 0; i--) {
            PoemShape.Stanza s = shape.stanzas().get(i);
            if (s.title() != null && s.title().toLowerCase(Locale.ROOT).contains("verse")) return s.form();
        }
        return shape.nextStanza(shape.stanzas().size());
    }

    /** A bridge: four lines, as long as a verse's, rhyming AABB with new sounds. */
    private static List<Form.Line> bridgeForm(PoemShape shape) {
        List<Form.Line> verse = verseForm(shape);
        int syllables = verse.isEmpty() ? 0 : verse.get(0).syllables();
        return List.of(new Form.Line(syllables, 'A', null), new Form.Line(syllables, 'A', null),
                new Form.Line(syllables, 'B', null), new Form.Line(syllables, 'B', null));
    }

    private static int verses(PoemShape shape) {
        return (int) shape.stanzas().stream().filter(s -> s.title() != null && s.title().toLowerCase(Locale.ROOT).contains("verse")).count();
    }

    private static String poemText(PoemShape shape) {
        return shape.text();
    }

    /** The document with "//" comment lines blanked, the same length, so the analysis can't mark its own notes. */
    private static String poemOnly(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (String line : text.split("\n", -1)) {
            if (!out.isEmpty()) out.append('\n');
            out.append(PoemLexer.isCommentLine(line) ? " ".repeat(line.length()) : line);
        }
        return out.toString();
    }

    private record CaretWord(String text, String line, int column, int start, int end) {}

    private CaretWord caretWord() {
        int index = editor.getCaretLineNumber();
        Element root = editor.getDocument().getDefaultRootElement();
        int lineStart = root.getElement(index).getStartOffset();
        int column = editor.getCaretPosition() - lineStart;
        String text = editor.lineText(index);
        Poem poem = PoemParser.parse(text);
        if (poem.lines().isEmpty()) return null;
        for (Poem.Word w : poem.lines().get(0).words()) {
            if (column >= w.start() && column <= w.end()) {
                return new CaretWord(w.text(), text, w.start(), lineStart + w.start(), lineStart + w.end());
            }
        }
        return null;
    }

    // -------------------------------------------------------------------------

    private static List<String> lines(PoemShape.Stanza s) {
        List<String> out = new ArrayList<>();
        if (s.title() != null) out.add("[" + s.title() + "]");
        for (PoemShape.Line l : s.lines()) out.add(l.text().strip());
        return out;
    }

    private static String html(List<String> lines) {
        StringBuilder out = new StringBuilder();
        for (String l : lines) {
            if (!out.isEmpty()) out.append("<br>");
            if (l.startsWith("[")) out.append(Popups.grey(Popups.escape(l)));
            else out.append(Popups.escape(l));
        }
        return out.toString();
    }

    private static String lastLine(String text) {
        List<String> lines = text.strip().lines().filter(l -> !l.isBlank()).toList();
        return lines.isEmpty() ? "" : lines.get(lines.size() - 1).strip();
    }

    private static String about(String heading, String text) {
        return Popups.preview().heading(heading).paragraph(Popups.escape(text)).fragment();
    }

    private static Object last(List<Choice> after) {
        return after.get(after.size() - 1).value();
    }
}
