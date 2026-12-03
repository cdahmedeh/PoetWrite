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
import net.cdahmedeh.poetwrite.analysis.RhymeMatcher;
import net.cdahmedeh.poetwrite.lexicon.Lexicon;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.Link;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.Related;
import net.cdahmedeh.poetwrite.lexicon.Lexicon.Sense;
import net.cdahmedeh.poetwrite.pronunciation.Pronunciation;
import net.cdahmedeh.poetwrite.pronunciation.Syllables;
import net.cdahmedeh.poetwrite.search.RhymeSearch;
import net.cdahmedeh.poetwrite.search.RhymeSearch.Suggestion;
import net.cdahmedeh.poetwrite.search.RhymeSearch.Target;
import net.cdahmedeh.poetwrite.search.WordFinder;
import net.cdahmedeh.poetwrite.search.WordFinder.Alliterating;
import net.cdahmedeh.poetwrite.search.WordFinder.Found;
import net.cdahmedeh.poetwrite.search.WordFinder.Kind;
import net.cdahmedeh.poetwrite.ui.WizardFlow.Choice;

import javax.swing.text.BadLocationException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The autocomplete's queries:
 * <pre>
 *   rhyme with ─┬─ previous line ─────────────┬─┬─ means ──────────┬─ [word...] ─ results
 *               ├─ next line ─────────────────┤ ├─ opposite of ────┤
 *               ├─ a specific line ─ [line...] ┤ ├─ a kind of ──────┤
 *               └─ matching pattern ─ A, B... ┘ ├─ broader than ───┤
 *                                               ├─ a part of ──────┤
 *                                               ├─ contains ───────┤
 *                                               ├─ associated with ┘
 *                                               └─ any word ─────────────────── results
 *
 *   find words for ─ [word...] ─ same meaning, opposite, kinds of... ─ results
 *
 *   start like ─ [word...] ─ means ─ [word...] ─ results
 * </pre>
 * <b>Rhyme with:</b> "previous line" and "next line" are the nearest lines
 * with words above and below the caret; "a specific line" lists them all, to
 * filter by number or text. "Matching pattern" rhymes with every line of one
 * of the poem's rhyme groups. Then how the results relate to a word: they
 * mean something like it ({@link RhymeSearch#search}), are its opposite, a
 * kind of it, and so on ({@link RhymeSearch#searchLinked}), or "any word"
 * that rhymes ({@link RhymeSearch#searchAny}).
 *
 * <b>Find words for:</b> words linked to the chosen word in meaning or
 * sound ({@link WordFinder}). The relationship pane counts what each finds.
 *
 * <b>Start like:</b> alliteration. Words meaning something like the second
 * word that start with the first word's sound.
 *
 * A search field completes dictionary words, and also offers what's typed
 * as it is. Left empty in "find words for" and "start like", it offers the
 * words of the caret's line and the line before. Results show the word's
 * stress shape ("x/") or, for rhymes, how strongly they rhyme ("2~").
 * Choosing one types it at the caret.
 *
 * Lines and patterns come from the latest analysis, so they're instant.
 * Word completions and results run on the {@link Worker}.
 */
final class WordWizard implements WizardFlow {

    private static final int MAX_COMPLETIONS = 30;
    private static final int MAX_RESULTS = 40;
    private static final int MAX_SENSES_SHOWN = 3;
    private static final int MAX_SAMPLE = 12;

    // Icons for the options in each pane. Rows that are the poem's own lines
    // and words, and results, have none.
    private static final String RHYME_ICON = "icons/rhyme.svg";
    private static final String FIND_ICON = "icons/find.svg";
    private static final String START_ICON = "icons/start-like.svg";
    private static final String PREVIOUS_LINE_ICON = "icons/previous-line.svg";
    private static final String NEXT_LINE_ICON = "icons/next-line.svg";
    private static final String SPECIFIC_LINE_ICON = "icons/specific-line.svg";
    private static final String PATTERN_ICON = "icons/pattern.svg";
    private static final String MEANS_ICON = "icons/means.svg";
    private static final String ANY_WORD_ICON = "icons/any-word.svg";

    private enum Step { RHYME, PATTERN, LINE, MEANS, ANY, FIND, START }

    /** A rhyme search by a dictionary link: opposite of, a kind of... */
    private record RhymeLink(Link link) {}

    /** What to rhyme with: one line's last word, or every line in a pattern. */
    private record Targets(List<Target> targets, List<LineAnalysis> lines) {}

    /** The word to find words for. */
    private record FindWord(String word) {}

    /** One way of finding words for a word, with what it found. */
    private record FindKind(String word, Kind kind, List<Found> found) {}

    /** The word whose first sound to alliterate with. */
    private record SoundOf(String word) {}

    private final EditorArea editor;
    private final PoemAnalysis analysis;
    private final Worker worker;
    private final Runnable close;

    /**
     * @param analysis the latest analysis, for lines and patterns
     * @param close    closes the wizard's window
     */
    WordWizard(EditorArea editor, PoemAnalysis analysis, Worker worker, Runnable close) {
        this.editor = editor;
        this.analysis = analysis;
        this.worker = worker;
        this.close = close;
    }

    @Override
    public boolean hasNext(List<Choice> chain) {
        return chain.isEmpty() || chosenWord(last(chain)) == null;
    }

    @Override
    public boolean searches(List<Choice> chain) {
        if (chain.isEmpty()) return false;
        Object last = last(chain);
        return last == Step.MEANS || last instanceof RhymeLink || last == Step.LINE
                || last == Step.FIND || last == Step.START;
    }

    @Override
    public void rows(List<Choice> chain, String typed, Consumer<List<Choice>> deliver) {
        if (chain.isEmpty()) {
            deliver.accept(List.of(
                    Choice.of(Strings.WIZARD_RHYME_WITH, Step.RHYME).withIcon(RHYME_ICON)
                            .withPreview(Popups.preview().heading(Strings.WIZARD_RHYME_WITH).paragraph(Strings.ABOUT_RHYME).fragment()),
                    Choice.of(Strings.WIZARD_FIND, Step.FIND).withIcon(FIND_ICON)
                            .withPreview(Popups.preview().heading(Strings.WIZARD_FIND).paragraph(Strings.ABOUT_FIND).fragment()),
                    Choice.of(Strings.WIZARD_START_LIKE, Step.START).withIcon(START_ICON)
                            .withPreview(Popups.preview().heading(Strings.WIZARD_START_LIKE).paragraph(Strings.ABOUT_START).fragment())));
            return;
        }
        Object last = last(chain);
        if (last == Step.RHYME) deliver.accept(targetRows());
        else if (last == Step.PATTERN) deliver.accept(patternRows());
        else if (last == Step.LINE) deliver.accept(lineRows(typed));
        else if (last instanceof Targets) deliver.accept(relationshipRows());
        else if (last instanceof SoundOf) deliver.accept(List.of(meansRow()));
        else if (last == Step.MEANS || last instanceof RhymeLink) completions(typed, deliver);
        else if (last == Step.ANY) anyResults(targetsOf(chain), deliver);
        else if (last instanceof String meaning && soundOf(chain) != null) alliterating(soundOf(chain), meaning, deliver);
        else if (last instanceof String word && rhymeLink(chain) != null) linkedResults(targetsOf(chain), word, rhymeLink(chain), deliver);
        else if (last instanceof String meaning) results(targetsOf(chain), meaning, deliver);
        else if (last == Step.FIND) wordChoices(typed, FindWord::new, deliver);
        else if (last instanceof FindWord word) kindRows(word.word(), deliver);
        else if (last instanceof FindKind kind) foundRows(kind, deliver);
        else if (last == Step.START) wordChoices(typed, SoundOf::new, deliver);
        else deliver.accept(List.of());
    }

    @Override
    public void finish(List<Choice> chain) {
        String word = chosenWord(last(chain));
        if (word != null) insert(word);
        close.run();
    }

    /** The word a final choice types, or null if the choice isn't final. */
    private static String chosenWord(Object value) {
        if (value instanceof Suggestion suggestion) return suggestion.word();
        if (value instanceof Found found) return found.word();
        if (value instanceof Alliterating alliterating) return alliterating.word();
        return null;
    }

    private static Choice meansRow() {
        return Choice.of(Strings.WIZARD_MEANS, Step.MEANS).withIcon(MEANS_ICON);
    }

    @Override
    public void cancel() {
        close.run();
    }

    // -------------------------------------------------------------------------
    // Panes from the analysis

    private List<Choice> targetRows() {
        int caretLine = editor.getCaretLineNumber();
        return List.of(
                lineChoice(Strings.WIZARD_PREVIOUS_LINE, nearestLine(caretLine, -1), Strings.PREVIEW_NO_LINE_ABOVE)
                        .withIcon(PREVIOUS_LINE_ICON),
                lineChoice(Strings.WIZARD_NEXT_LINE, nearestLine(caretLine, +1), Strings.PREVIEW_NO_LINE_BELOW)
                        .withIcon(NEXT_LINE_ICON),
                Choice.of(Strings.WIZARD_SPECIFIC_LINE, Step.LINE).withIcon(SPECIFIC_LINE_ICON)
                        .withPreview(Popups.preview().heading(Strings.WIZARD_SPECIFIC_LINE).paragraph(Strings.ABOUT_SPECIFIC_LINE).fragment()),
                patternChoice().withIcon(PATTERN_ICON));
    }

    /**
     * Every line with words, "9  The sky is painted...", filtered by what's
     * typed: a line number ("9" finds 9, 19...) or text anywhere in the line.
     */
    private List<Choice> lineRows(String typed) {
        String filter = typed.strip().toLowerCase();
        List<Choice> rows = new ArrayList<>();
        for (LineAnalysis line : analysis.lines()) {
            if (line.number() <= 0 || line.words().isEmpty()) continue;
            String number = String.valueOf(line.number());
            boolean matches = filter.isEmpty()
                    || (filter.chars().allMatch(Character::isDigit) ? number.startsWith(filter) : line.text().toLowerCase().contains(filter));
            if (!matches) continue;
            rows.add(lineChoice(number + "  " + line.text().strip(), line, null));
        }
        if (rows.isEmpty()) rows.add(Choice.status(Strings.WIZARD_NO_LINES));
        return rows;
    }

    /** How the results should relate to a word, or "any word". */
    private static List<Choice> relationshipRows() {
        List<Choice> rows = new ArrayList<>();
        rows.add(meansRow().withPreview(about(Strings.WIZARD_MEANS, Strings.ABOUT_MEANS)));
        for (Link link : RHYME_LINKS) {
            rows.add(Choice.of(rhymeLinkLabel(link), new RhymeLink(link)).withIcon(linkIcon(link))
                    .withPreview(about(rhymeLinkLabel(link), rhymeLinkAbout(link))));
        }
        rows.add(Choice.of(Strings.WIZARD_ANY_WORD, Step.ANY).withIcon(ANY_WORD_ICON)
                .withPreview(about(Strings.WIZARD_ANY_WORD, Strings.ABOUT_ANY_WORD)));
        return rows;
    }

    private static final List<Link> RHYME_LINKS = List.of(
            Link.OPPOSITE, Link.NARROWER, Link.BROADER, Link.PARTS, Link.WHOLES, Link.ASSOCIATED);

    private static String about(String heading, String text) {
        return Popups.preview().heading(heading).paragraph(text).fragment();
    }

    /** The icon for a dictionary link, the same wherever the wizard offers it. */
    private static String linkIcon(Link link) {
        return switch (link) {
            case SAME_MEANING -> "icons/same-meaning.svg";
            case OPPOSITE -> "icons/opposite.svg";
            case NARROWER -> "icons/kinds.svg";
            case BROADER -> "icons/broader.svg";
            case PARTS -> "icons/parts.svg";
            case WHOLES -> "icons/contains.svg";
            case ASSOCIATED -> "icons/associated.svg";
        };
    }

    private static String kindIcon(Kind kind) {
        return switch (kind) {
            case SOUNDS_THE_SAME -> "icons/sounds-same.svg";
            case SOUNDS_LIKE -> "icons/sounds-like.svg";
            default -> linkIcon(kind.link);
        };
    }

    private static String rhymeLinkLabel(Link link) {
        return switch (link) {
            case SAME_MEANING -> Strings.WIZARD_MEANS;
            case OPPOSITE -> Strings.WIZARD_OPPOSITE_OF;
            case NARROWER -> Strings.WIZARD_A_KIND_OF;
            case BROADER -> Strings.WIZARD_BROADER_THAN;
            case PARTS -> Strings.WIZARD_A_PART_OF;
            case WHOLES -> Strings.WIZARD_CONTAINS;
            case ASSOCIATED -> Strings.WIZARD_ASSOCIATED_WITH;
        };
    }

    private static String rhymeLinkAbout(Link link) {
        return switch (link) {
            case SAME_MEANING -> Strings.ABOUT_MEANS;
            case OPPOSITE -> Strings.ABOUT_OPPOSITE_OF;
            case NARROWER -> Strings.ABOUT_A_KIND_OF;
            case BROADER -> Strings.ABOUT_BROADER_THAN;
            case PARTS -> Strings.ABOUT_A_PART_OF;
            case WHOLES -> Strings.ABOUT_CONTAINS;
            case ASSOCIATED -> Strings.ABOUT_ASSOCIATED_WITH;
        };
    }

    /** The nearest line with analysed words above (-1) or below (+1) the caret's. */
    private LineAnalysis nearestLine(int from, int direction) {
        int count = editor.getDocument().getDefaultRootElement().getElementCount();
        for (int line = from + direction; line >= 0 && line < count; line += direction) {
            LineAnalysis info = analysis.find(line, editor.lineText(line));
            if (info != null && !info.words().isEmpty()) return info;
        }
        return null;
    }

    /** A row choosing a line's last word to rhyme with, or a disabled one saying why there's none. */
    private Choice lineChoice(String label, LineAnalysis line, String missing) {
        if (line == null) {
            return new Choice(label, null, false, false, null, Popups.preview().heading(label).paragraph(missing).fragment(), null);
        }
        WordAnalysis word = line.words().get(line.words().size() - 1);
        String preview = Popups.preview()
                .heading(Strings.PREVIEW_LINE.formatted(line.number()))
                .row(Strings.PREVIEW_LAST_WORD, "<b>" + Popups.escape(word.text()) + "</b>")
                .wrapped(Strings.PREVIEW_TEXT, Popups.escape(line.text()))
                .fragment();
        return Choice.of(label, new Targets(List.of(target(word)), List.of(line))).withPreview(preview);
    }

    /** The poem's rhyme groups, each with its lines, in order of first appearance. */
    private Map<String, List<LineAnalysis>> patterns() {
        Map<String, List<LineAnalysis>> groups = new LinkedHashMap<>();
        for (LineAnalysis line : analysis.lines()) {
            if (line.hasRhyme() && !line.words().isEmpty()) {
                groups.computeIfAbsent(line.letter(), letter -> new ArrayList<>()).add(line);
            }
        }
        return groups;
    }

    private Choice patternChoice() {
        Map<String, List<LineAnalysis>> groups = patterns();
        if (groups.isEmpty()) {
            return new Choice(Strings.WIZARD_MATCHING_PATTERN, null, false, false, null,
                    Popups.preview().heading(Strings.PREVIEW_PATTERNS).paragraph(Strings.PREVIEW_NO_PATTERNS).fragment(), null);
        }
        Popups preview = Popups.preview().heading(Strings.PREVIEW_PATTERNS);
        for (Map.Entry<String, List<LineAnalysis>> group : groups.entrySet()) {
            preview.row("<b>" + letter(group.getKey()) + "</b>", Popups.escape(ending(group.getValue().get(0))));
        }
        return Choice.of(Strings.WIZARD_MATCHING_PATTERN, Step.PATTERN).withPreview(preview.fragment());
    }

    private List<Choice> patternRows() {
        List<Choice> rows = new ArrayList<>();
        for (Map.Entry<String, List<LineAnalysis>> group : patterns().entrySet()) {
            List<Target> targets = new ArrayList<>();
            StringBuilder lines = new StringBuilder();
            for (LineAnalysis line : group.getValue()) {
                WordAnalysis word = line.words().get(line.words().size() - 1);
                targets.add(target(word));
                if (!lines.isEmpty()) lines.append(", ");
                lines.append(Popups.escape(Strings.HOVER_PARTNER.formatted(word.text(), line.number())));
            }
            String label = Strings.WIZARD_PATTERN_ROW.formatted(group.getKey(), ending(group.getValue().get(0)));
            rows.add(Choice.of(label, new Targets(targets, group.getValue()))
                    .withPreview(Popups.preview()
                            .row(Strings.HOVER_RHYMING_PATTERN, "<b>" + letter(group.getKey()) + "</b>")
                            .row(Strings.HOVER_ENDS_IN, Popups.escape(ending(group.getValue().get(0))))
                            .wrapped(Strings.PREVIEW_LINES, lines.toString()).fragment()));
        }
        return rows;
    }

    // -------------------------------------------------------------------------
    // Panes from the worker

    private void completions(String typed, Consumer<List<Choice>> deliver) {
        if (typed.isEmpty()) {
            deliver.accept(List.of());
            return;
        }
        worker.run(tools -> {
            Lexicon lexicon = tools.lexicon();
            if (lexicon == null) return List.of(Choice.status(Strings.WIZARD_NO_DICTIONARY));
            List<Choice> rows = new ArrayList<>();
            for (String word : lexicon.complete(typed, MAX_COMPLETIONS)) {
                rows.add(Choice.of(word, word).withPreview(wordPreview(word, tools)));
            }
            if (rows.isEmpty()) rows.add(Choice.status(Strings.WIZARD_NO_WORDS));
            return rows;
        }, deliver);
    }

    private void results(Targets targets, String meaning, Consumer<List<Choice>> deliver) {
        suggestionRows(tools -> RhymeSearch.search(targets.targets(), meaning, tools.lexicon(), tools.pronouncer(), MAX_RESULTS),
                meaning, targets, deliver);
    }

    private void linkedResults(Targets targets, String word, Link link, Consumer<List<Choice>> deliver) {
        suggestionRows(tools -> RhymeSearch.searchLinked(targets.targets(), word, link, tools.lexicon(), tools.pronouncer(), MAX_RESULTS),
                word, targets, deliver);
    }

    private void anyResults(Targets targets, Consumer<List<Choice>> deliver) {
        suggestionRows(tools -> RhymeSearch.searchAny(targets.targets(), tools.lexicon(), tools.pronouncer(), MAX_RESULTS),
                null, targets, deliver);
    }

    /** Runs a rhyme search on the worker and turns its suggestions into rows. */
    private void suggestionRows(Function<Worker.Tools, List<Suggestion>> search, String word, Targets targets,
                                Consumer<List<Choice>> deliver) {
        worker.run(tools -> {
            if (tools.lexicon() == null || tools.pronouncer() == null) {
                return List.of(Choice.status(Strings.WIZARD_NO_DICTIONARY));
            }
            List<Choice> rows = new ArrayList<>();
            for (Suggestion suggestion : search.apply(tools)) {
                Choice row = Choice.of(suggestion.word(), suggestion)
                        .withPreview(preview(suggestion, word, lineOf(suggestion.target(), targets), tools))
                        .withDetail(strength(suggestion));
                rows.add(suggestion.full() ? row : row.asMuted());
            }
            if (rows.isEmpty()) rows.add(Choice.status(Strings.WIZARD_NO_RHYMES));
            return rows;
        }, deliver);
    }

    /**
     * Everything about a suggestion: how it fits the query first (its rhyme,
     * then its meaning and link to the word searched), then how it sounds.
     * Runs on the worker.
     */
    private String preview(Suggestion suggestion, String meaning, LineAnalysis targetLine, Worker.Tools tools) {
        // "Any word" results have no link; their meaning is their most common one.
        Sense sense = suggestion.related() != null ? suggestion.related().sense()
                : tools.lexicon().senses(suggestion.word()).stream().findFirst().orElse(null);
        Popups popup = Popups.preview()
                .heading(suggestion.word(), sense == null ? null : sense.partOfSpeech().label);
        addRhyme(popup, suggestion, targetLine);
        popup.section();
        if (sense != null) popup.wrapped(Strings.PREVIEW_MEANING, Popups.escape(sense.definition()));
        if (suggestion.related() != null) popup.wrapped(Strings.PREVIEW_LINK, Popups.escape(link(suggestion, meaning)));
        addRelatedAndSound(popup, suggestion.word(), suggestion.phonemes(), sense == null ? List.of() : List.of(sense), tools);
        return popup.fragment();
    }

    /**
     * How a suggestion rhymes, as a group of its own, like the gutter's:
     * <pre>
     *   Rhyme         2~  Slant rhyme: same vowel sound
     *   Rhymes On     -ension, 2 syllables
     *   Rhymes With   obsessions (line 3)  ·  A=
     * </pre>
     * The mark takes the colour of the target line's rhyme group, and the
     * group's letter follows the line, when it has one.
     */
    private void addRhyme(Popups popup, Suggestion suggestion, LineAnalysis line) {
        LineRhyme group = line == null ? null : line.rhyme();
        String mark = "<b>" + Popups.escape(strength(suggestion)) + "</b>";
        if (group != null) mark = Popups.coloured(mark, Theme.rhymeColour(group.letter()));
        String syllables = suggestion.syllables() == 1 ? Strings.PREVIEW_ONE_SYLLABLE
                : Strings.PREVIEW_SYLLABLES.formatted(suggestion.syllables());
        String with = Popups.escape(line == null ? suggestion.target().word()
                : Strings.HOVER_PARTNER.formatted(suggestion.target().word(), line.number()));
        if (group != null) {
            with += " &nbsp;\u00B7&nbsp; " + Popups.coloured("<b>" + Popups.escape(group.letter() + RhymePopup.mark(line))
                    + "</b>", Theme.rhymeColour(group.letter()));
        }
        popup.wrapped(Strings.PREVIEW_RHYME, mark + "&nbsp;&nbsp;" + Popups.escape(kind(suggestion.kind())))
                .row(Strings.PREVIEW_RHYMES_ON, Popups.escape("-" + suggestion.ending()) + ", " + syllables)
                .wrapped(Strings.HOVER_RHYMES_WITH, with);
    }

    /** The line whose last word is this target, or null. */
    private static LineAnalysis lineOf(Target target, Targets targets) {
        for (int i = 0; i < targets.targets().size(); i++) {
            if (targets.targets().get(i) == target) return targets.lines().get(i);
        }
        return null;
    }

    /**
     * How strongly a suggestion rhymes, for the right edge of its row: how
     * many syllables rhyme, then the gutter's mark. "1" exact, "2~" slant,
     * "1=" the same unstressed ending.
     */
    static String strength(Suggestion suggestion) {
        String mark = switch (suggestion.kind()) {
            case FULL -> "";
            case ENDING -> "=";
            default -> "~";
        };
        return suggestion.syllables() + mark;
    }

    private static String sense(Sense sense) {
        return "<i>" + sense.partOfSpeech().label + "</i> &nbsp;" + Popups.escape(sense.definition());
    }

    private static String kind(RhymeMatcher.Kind kind) {
        return switch (kind) {
            case FULL -> Strings.RHYME_FULL;
            case VOWEL -> Strings.RHYME_VOWEL;
            case CONSONANTS -> Strings.RHYME_CONSONANTS;
            default -> Strings.RHYME_ENDING;
        };
    }

    private static String link(Suggestion suggestion, String meaning) {
        return link(suggestion.related(), suggestion.through(), meaning);
    }

    private static String link(Related related, String through, String meaning) {
        String to = through != null ? through : meaning;
        String link = (switch (related.relation()) {
            case SYNONYM -> Strings.LINK_SYNONYM;
            case SIMILAR -> Strings.LINK_SIMILAR;
            case BROADER -> Strings.LINK_BROADER;
            case NARROWER -> Strings.LINK_NARROWER;
            case FORM -> Strings.LINK_FORM;
            case NEIGHBOUR, ASSOCIATED -> Strings.LINK_NEIGHBOUR;
            case DEFINITION -> Strings.LINK_DEFINITION;
            case OPPOSITE -> Strings.LINK_OPPOSITE;
            case PART -> Strings.LINK_PART;
            case WHOLE -> Strings.LINK_WHOLE;
        }).formatted(to);
        return through == null ? link : Strings.LINK_THROUGH.formatted(link, meaning);
    }

    // -------------------------------------------------------------------------
    // Find words for, start like

    /**
     * A search field's rows for picking a word: what's typed, then dictionary
     * completions. Empty, the words of the caret's line and the one before.
     */
    private void wordChoices(String typed, Function<String, Object> value, Consumer<List<Choice>> deliver) {
        String text = typed.strip().toLowerCase();
        Set<String> words = new LinkedHashSet<>();
        if (text.isEmpty()) {
            int caretLine = editor.getCaretLineNumber();
            for (LineAnalysis line : new LineAnalysis[] {analysis.find(caretLine, editor.lineText(caretLine)),
                    nearestLine(caretLine, -1)}) {
                if (line == null) continue;
                for (WordAnalysis word : line.words()) {
                    String w = word.text().toLowerCase().replace('’', '\'');
                    if (w.chars().anyMatch(Character::isLetter) && !FunctionWords.contains(w)) words.add(w);
                }
            }
        } else if (text.chars().allMatch(c -> Character.isLetter(c) || c == '\'' || c == '-')) {
            words.add(text);
        }
        worker.run(tools -> {
            Lexicon lexicon = tools.lexicon();
            if (!text.isEmpty() && lexicon != null) words.addAll(lexicon.complete(text, MAX_COMPLETIONS));
            List<Choice> rows = new ArrayList<>();
            for (String word : words) {
                rows.add(Choice.of(word, value.apply(word)).withPreview(wordPreview(word, tools)));
            }
            return rows;
        }, deliver);
    }

    /**
     * A word to pick, as the word hover shows it: its first meanings, the
     * words related through them, then how it sounds. Runs on the worker.
     */
    private static String wordPreview(String word, Worker.Tools tools) {
        Popups popup = Popups.preview().heading(word);
        List<Sense> all = tools.lexicon() == null ? List.of() : tools.lexicon().senses(word);
        List<Sense> senses = all.subList(0, Math.min(MAX_SENSES_SHOWN, all.size()));
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < senses.size(); i++) {
            if (i > 0) text.append("<br><br>");
            text.append(sense(senses.get(i)));
        }
        if (!text.isEmpty()) popup.wrapped(Strings.PREVIEW_MEANING, text.toString());
        Pronunciation pronunciation = tools.pronouncer() == null ? null : tools.pronouncer().pronounce(word);
        addRelatedAndSound(popup, word, pronunciation == null ? null : pronunciation.phonemes(), senses, tools);
        return popup.fragment();
    }

    // How many related words to show for each link.
    private static final int MAX_RELATED = 4;
    private static final int MAX_HOMOPHONES = 4;

    /**
     * The groups that follow a word's meaning everywhere it's previewed, as
     * in the word hover: words related through the meanings shown
     * ({@link RelatedPopup}), then how it sounds, with words that sound the
     * same. Runs on the worker.
     */
    private static void addRelatedAndSound(Popups popup, String word, List<String> phonemes, List<Sense> senses,
                                           Worker.Tools tools) {
        Lexicon lexicon = tools.lexicon();
        if (lexicon != null && !senses.isEmpty()) {
            RelatedPopup.addRows(popup, lexicon.linkedThrough(WordFinder.dictionaryForm(word, lexicon), senses, MAX_RELATED, word));
        }
        if (phonemes == null) return;
        addSound(popup.section(), word, phonemes);
        if (lexicon != null && tools.pronouncer() != null) {
            List<String> homophones = tools.pronouncer().homophones(word).stream()
                    .filter(lexicon::isRealWord).limit(MAX_HOMOPHONES).toList();
            if (!homophones.isEmpty()) popup.row(Strings.HOVER_HOMOPHONES, Popups.escape(String.join(", ", homophones)));
        }
    }

    /** Pronunciation, then syllables with the stress shape: "2 · shad·ow · /x". */
    private static void addSound(Popups popup, String word, List<String> phonemes) {
        List<List<String>> syllables = Syllables.split(phonemes);
        List<String> written = Syllables.written(word, phonemes, syllables);
        popup.row(Strings.HOVER_PRONUNCIATION, Popups.escape(Syllables.respell(syllables)))
                .row(Strings.HOVER_SYLLABLES, written.size() + " &nbsp;·&nbsp; " + Popups.escape(String.join("·", written))
                        + " &nbsp;·&nbsp; " + Popups.escape(WordFinder.stressShape(phonemes)));
    }

    /** One row per way of finding words that finds any, with how many. */
    private void kindRows(String word, Consumer<List<Choice>> deliver) {
        worker.run(tools -> {
            if (tools.lexicon() == null || tools.pronouncer() == null) {
                return List.of(Choice.status(Strings.WIZARD_NO_DICTIONARY));
            }
            List<Choice> rows = new ArrayList<>();
            for (Kind kind : Kind.values()) {
                List<Found> found = WordFinder.find(word, kind, tools.lexicon(), tools.pronouncer(), MAX_RESULTS);
                if (found.isEmpty()) continue;
                StringBuilder sample = new StringBuilder();
                for (int i = 0; i < Math.min(MAX_SAMPLE, found.size()); i++) {
                    if (i > 0) sample.append(", ");
                    sample.append(Popups.escape(found.get(i).word()));
                }
                if (found.size() > MAX_SAMPLE) sample.append("...");
                rows.add(Choice.of(kindLabel(kind), new FindKind(word, kind, found)).withIcon(kindIcon(kind))
                        .withDetail(String.valueOf(found.size()))
                        .withPreview(Popups.preview().heading(Strings.PREVIEW_KIND.formatted(kindLabel(kind), word))
                                .paragraph(sample.toString()).fragment()));
            }
            if (rows.isEmpty()) rows.add(Choice.status(Strings.WIZARD_NO_WORDS));
            return rows;
        }, deliver);
    }

    private void foundRows(FindKind kind, Consumer<List<Choice>> deliver) {
        worker.run(tools -> {
            List<Choice> rows = new ArrayList<>();
            for (Found found : kind.found()) {
                Popups popup = Popups.preview().heading(found.word(),
                        found.sense() == null ? null : found.sense().partOfSpeech().label);
                popup.wrapped(Strings.PREVIEW_LINK, Popups.escape(kindLink(kind.kind()).formatted(kind.word()))
                        + (found.from() == null ? "" : "<br>" + Popups.grey(Popups.escape(found.from().definition()))));
                if (found.sense() != null) popup.wrapped(Strings.PREVIEW_MEANING, Popups.escape(found.sense().definition()));
                addRelatedAndSound(popup, found.word(), found.phonemes(),
                        found.sense() == null ? List.of() : List.of(found.sense()), tools);
                rows.add(Choice.of(found.word(), found)
                        .withDetail(WordFinder.stressShape(found.phonemes()))
                        .withPreview(popup.fragment()));
            }
            return rows;
        }, deliver);
    }

    private void alliterating(String soundOf, String meaning, Consumer<List<Choice>> deliver) {
        worker.run(tools -> {
            if (tools.lexicon() == null || tools.pronouncer() == null) {
                return List.of(Choice.status(Strings.WIZARD_NO_DICTIONARY));
            }
            List<Choice> rows = new ArrayList<>();
            for (Alliterating word : WordFinder.alliterating(soundOf, meaning, tools.lexicon(), tools.pronouncer(), MAX_RESULTS)) {
                Sense sense = word.related().sense();
                Popups popup = Popups.preview().heading(word.word(), sense.partOfSpeech().label)
                        .wrapped(Strings.PREVIEW_ALLITERATION, Popups.escape(Strings.PREVIEW_STARTS_LIKE.formatted(soundOf)))
                        .wrapped(Strings.PREVIEW_MEANING, Popups.escape(sense.definition()))
                        .wrapped(Strings.PREVIEW_LINK, Popups.escape(link(word.related(), word.through(), meaning)));
                addRelatedAndSound(popup, word.word(), word.phonemes(), List.of(sense), tools);
                rows.add(Choice.of(word.word(), word)
                        .withDetail(WordFinder.stressShape(word.phonemes()))
                        .withPreview(popup.fragment()));
            }
            if (rows.isEmpty()) rows.add(Choice.status(Strings.WIZARD_NO_WORDS));
            return rows;
        }, deliver);
    }

    private static String kindLabel(Kind kind) {
        return switch (kind) {
            case SAME_MEANING -> Strings.KIND_SAME_MEANING;
            case OPPOSITE -> Strings.KIND_OPPOSITE;
            case BROADER -> Strings.KIND_BROADER;
            case NARROWER -> Strings.KIND_NARROWER;
            case PARTS -> Strings.KIND_PARTS;
            case WHOLES -> Strings.KIND_WHOLES;
            case ASSOCIATED -> Strings.KIND_ASSOCIATED;
            case SOUNDS_THE_SAME -> Strings.KIND_SOUNDS_THE_SAME;
            case SOUNDS_LIKE -> Strings.KIND_SOUNDS_LIKE;
        };
    }

    private static String kindLink(Kind kind) {
        return switch (kind) {
            case SAME_MEANING -> Strings.LINK_SYNONYM;
            case OPPOSITE -> Strings.LINK_OPPOSITE;
            case BROADER -> Strings.LINK_BROADER;
            case NARROWER -> Strings.LINK_NARROWER;
            case PARTS -> Strings.LINK_PART;
            case WHOLES -> Strings.LINK_WHOLE;
            case ASSOCIATED -> Strings.LINK_NEIGHBOUR;
            case SOUNDS_THE_SAME -> Strings.LINK_SOUNDS_THE_SAME;
            case SOUNDS_LIKE -> Strings.LINK_SOUNDS_LIKE;
        };
    }

    // -------------------------------------------------------------------------
    // Helpers

    private static Object last(List<Choice> chain) {
        return chain.get(chain.size() - 1).value();
    }

    private static Link rhymeLink(List<Choice> chain) {
        for (Choice choice : chain) {
            if (choice.value() instanceof RhymeLink link) return link.link();
        }
        return null;
    }

    private static String soundOf(List<Choice> chain) {
        for (Choice choice : chain) {
            if (choice.value() instanceof SoundOf sound) return sound.word();
        }
        return null;
    }

    private static Targets targetsOf(List<Choice> chain) {
        for (Choice choice : chain) {
            if (choice.value() instanceof Targets targets) return targets;
        }
        return new Targets(List.of(), List.of());
    }

    private static Target target(WordAnalysis word) {
        return new Target(word.text(), word.phonemes());
    }

    /** "-tions": the letters a line rhymes on. */
    private static String ending(LineAnalysis line) {
        return "-" + line.text().substring(line.rhyme().start(), line.rhyme().end());
    }

    private String letter(String letter) {
        return Popups.coloured(letter, Theme.rhymeColour(letter));
    }

    /** Types the word at the caret, with a space before it if it would touch a word. */
    private void insert(String word) {
        int caret = editor.getCaretPosition();
        String text = word;
        try {
            if (caret > 0 && Character.isLetterOrDigit(editor.getDocument().getText(caret - 1, 1).charAt(0))) {
                text = " " + word;
            }
        } catch (BadLocationException e) {
            // Insert as is.
        }
        editor.replaceSelection(text);
    }
}
