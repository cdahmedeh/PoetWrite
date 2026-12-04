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


package net.cdahmedeh.poetwrite.ai;

import net.cdahmedeh.poetwrite.ai.Chat.Message;
import net.cdahmedeh.poetwrite.ai.Chat.Options;
import net.cdahmedeh.poetwrite.ai.Checks.Rhymes;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * The AI writing assistant: asks the model, cleans up its reply, and
 * checks it against what was asked with PoetWrite's own analysis.
 *
 * <b>Rhyme is the hard part</b> for a small model, so it gets help on both
 * sides. Before: it's told which word to rhyme with and offered a few real
 * rhymes from PoetWrite's word lists. After: every line that should rhyme
 * is checked, and one that doesn't is sent back once, alone, to be
 * rewritten with a rhyme from the list ({@link #repair}). Each suggestion
 * comes with notes on how it measured up ("rhymes ABAB ✓", "8 · 8 · 9 · 8
 * syllables"), and a score to rank by.
 *
 * Blocks while the model writes; call off the UI thread.
 */
public final class Assistant {

    /** Told what's been written so far, as it comes. */
    public interface Listener {
        void writing(String soFar);
    }

    /**
     * Something the model wrote.
     *
     * @param title  its title, for a new poem, or null
     * @param lines  its lines; "" between stanzas, "[Chorus]" for a label
     * @param notes  how it measured up, for the preview
     * @param score  higher is better
     * @param asked  the instruction it was given, without the poem, to show
     */
    public record Suggestion(String title, List<String> lines, List<String> notes, double score, String asked) {
        public String text() {
            return String.join("\n", lines);
        }

        /** Its first line of verse. */
        public String firstLine() {
            for (String l : lines) if (!l.isBlank() && !l.startsWith("[")) return l;
            return "";
        }

        public boolean isEmpty() {
            return lines.stream().allMatch(String::isBlank);
        }
    }

    /** A replacement word, with its syllables. */
    public record Word(String text, int syllables) {}

    static final String YES = "✓", NO = "✗", SLANT = "~";

    private static final Options LINE = Options.of(0.9, 60);
    private static final Options STANZA = Options.of(0.85, 300);
    private static final Options POEM = Options.of(0.85, 800);
    private static final Options LIST = Options.of(0.9, 240);
    private static final Options ANSWER = Options.of(0.6, 420);
    private static final Options REPAIR = Options.of(0.7, 60);
    private static final int HINTS = 6;
    // At most this many lines sent back for their rhyme, per suggestion.
    private static final int REPAIRS = 4;

    private final Chat chat;
    private final Checks checks;
    private final Random random;

    public Assistant(Chat chat, Checks checks, Random random) {
        this.chat = chat;
        this.checks = checks;
        this.random = random;
    }

    // -------------------------------------------------------------------------
    // Going on

    /** A next line for stanza {@code stanza} of the poem. */
    public Suggestion nextLine(PoemShape shape, PoemShape.Expect expect, String direction, Listener listener,
                               BooleanSupplier cancelled) throws IOException {
        List<String> hints = expect.rhymesWith() == null ? List.of()
                : checks.rhymesFor(expect.rhymesWith(), expect.rhymePhonemes(), HINTS, random);
        String prompt = Prompts.nextLine(shape, expect, hints, direction);
        String line = Cleanup.line(ask(prompt, LINE, listener, cancelled));
        return judgeLine(line, expect, existing(shape), instruction(prompt));
    }

    /**
     * A new stanza: the next one, an ending, a verse or a bridge.
     *
     * @param what  "the next stanza", "a final stanza that brings the poem to a close"...
     * @param label its section label, "[Verse 3]", or null
     */
    public Suggestion stanza(PoemShape shape, List<Form.Line> form, String what, String label, String direction,
                             Listener listener, BooleanSupplier cancelled) throws IOException {
        String prompt = Prompts.nextStanza(shape, form, label, what, direction);
        return stanzaFrom(ask(prompt, STANZA, listener, cancelled), form, label, existing(shape), instruction(prompt), listener, cancelled);
    }

    /**
     * The next few lines, in the stanza: as many as {@code next} has, with
     * its rhymes among them and with the lines above.
     */
    public Suggestion lines(PoemShape shape, PoemShape.Continuation next, String direction, Listener listener,
                            BooleanSupplier cancelled) throws IOException {
        java.util.Map<Integer, List<String>> hints = new java.util.HashMap<>();
        for (var e : next.rhymesWith().entrySet()) {
            hints.put(e.getKey(), checks.rhymesFor(e.getValue().endWord(), e.getValue().endPhonemes(), HINTS, random));
        }
        String prompt = Prompts.nextLines(shape, next, hints, direction);
        Suggestion s = stanzaFrom(ask(prompt, STANZA, listener, cancelled), next.lines(), null, existing(shape),
                instruction(prompt), listener, cancelled);
        // How the lines meant to rhyme with the poem above did.
        List<String> notes = new ArrayList<>(s.notes());
        double score = s.score();
        for (var e : next.rhymesWith().entrySet()) {
            if (e.getKey() >= s.lines().size()) continue;
            String line = s.lines().get(e.getKey());
            String with = e.getValue().endWord();
            Rhymes r = checks.rhymes(line, with, e.getValue().endPhonemes());
            String end = checks.endWord(line);
            switch (r) {
                case EXACT -> { notes.add(end + " rhymes with " + with + " " + YES); score += 3; }
                case SLANT -> { notes.add(end + " slant-rhymes with " + with + " " + SLANT); score += 1.5; }
                default -> { notes.add(end + " doesn't rhyme with " + with + " " + NO); score -= 2; }
            }
        }
        return new Suggestion(null, s.lines(), notes, score, s.asked());
    }

    /**
     * Several stanzas at once, each in {@code form}, with a blank line
     * between them.
     */
    public Suggestion stanzas(PoemShape shape, List<Form.Line> form, int count, String what, String direction,
                              Listener listener, BooleanSupplier cancelled) throws IOException {
        if (count <= 1) return stanza(shape, form, what, null, direction, listener, cancelled);
        String prompt = Prompts.nextStanzas(shape, form, count, what, direction);
        String reply = ask(prompt, Options.of(0.85, Math.min(1400, 320 * count)), listener, cancelled);
        List<List<String>> groups = Cleanup.stanzas(reply);
        List<String> out = new ArrayList<>(), notes = new ArrayList<>();
        double score = 0;
        int n = 0;
        for (List<String> group : groups) {
            if (n >= count || cancelled.getAsBoolean()) break;
            List<String> verse = group.stream().filter(l -> !l.startsWith("[")).toList();
            if (verse.isEmpty()) continue;
            n++;
            Suggestion one = stanzaFrom(String.join("\n", verse), form, null, existing(shape), "", listener, cancelled);
            if (!out.isEmpty()) out.add("");
            out.addAll(one.lines());
            for (String note : one.notes()) notes.add("stanza " + n + ": " + note);
            score += one.score();
        }
        if (n < count) {
            notes.add(n + " of " + count + " stanzas " + SLANT);
            score -= 3;
        }
        return new Suggestion(null, out, notes, score, instruction(prompt));
    }

    // -------------------------------------------------------------------------
    // Rewriting

    public Suggestion rewriteLine(PoemShape shape, PoemShape.Line line, PoemShape.Expect keep, String how,
                                  Listener listener, BooleanSupplier cancelled) throws IOException {
        List<String> hints = keep.rhymesWith() == null ? List.of()
                : checks.rhymesFor(keep.rhymesWith(), keep.rhymePhonemes(), HINTS, random);
        String prompt = Prompts.rewriteLine(shape, line, keep, hints, how);
        String text = Cleanup.line(ask(prompt, LINE, listener, cancelled));
        Set<String> existing = existing(shape);
        existing.remove(normal(line.text()));
        Suggestion s = judgeLine(text, keep, existing, instruction(prompt));
        if (normal(text).equals(normal(line.text()))) return new Suggestion(null, s.lines(), List.of("unchanged " + NO), -50, s.asked());
        return s;
    }

    public Suggestion rewriteStanza(PoemShape shape, PoemShape.Stanza stanza, int number, String how,
                                    Listener listener, BooleanSupplier cancelled) throws IOException {
        String prompt = Prompts.rewriteStanza(shape, stanza, number, how);
        String label = stanza.title() == null ? null : "[" + stanza.title() + "]";
        Set<String> existing = existing(shape);
        for (PoemShape.Line l : stanza.lines()) existing.remove(normal(l.text()));
        return stanzaFrom(ask(prompt, STANZA, listener, cancelled), stanza.form(), label, existing, instruction(prompt), listener, cancelled);
    }

    // -------------------------------------------------------------------------
    // A new poem

    public Suggestion newPoem(String topic, Form form, String mood, Listener listener, BooleanSupplier cancelled) throws IOException {
        String prompt = Prompts.newPoem(topic, form, mood);
        String reply = ask(prompt, POEM, listener, cancelled);
        String title = Cleanup.title(reply);
        List<List<String>> groups = Cleanup.stanzas(reply);

        List<String> out = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        double score = 0;
        int[] budget = {REPAIRS};
        int repaired = 0, group = 0;
        List<List<String>> written = new ArrayList<>();
        for (int s = 0; s < form.sections().size(); s++) {
            Form.Section section = form.sections().get(s);
            List<String> lines;
            if (section.repeats() >= 0 && section.repeats() < written.size()) {
                lines = new ArrayList<>(written.get(section.repeats()));     // a chorus, word for word
            } else if (group < groups.size()) {
                lines = new ArrayList<>(groups.get(group++));
                if (!lines.isEmpty() && lines.get(0).startsWith("[")) lines.remove(0);
                if (form.lineCount() > 1 && !cancelled.getAsBoolean()) {
                    listener.writing(String.join("\n", lines) + "\n\n(checking the rhymes...)");
                    repaired += repair(lines, section.lines(), budget, cancelled);
                }
            } else {
                break;
            }
            written.add(lines);
            if (!out.isEmpty()) out.add("");
            if (section.title() != null) out.add(section.title());
            out.addAll(lines);
            if (section.repeats() < 0) {
                Judged j = judgeStanza(lines, section.lines());
                score += j.score;
                if (j.problem != null) notes.add((section.title() != null ? section.title() : "stanza " + (s + 1)) + ": " + j.problem);
            }
        }
        // Stanzas beyond the form, when it was loose about how many.
        while (group < groups.size() && form.name().equals("free verse")) {
            out.add("");
            out.addAll(groups.get(group++));
        }
        if (notes.isEmpty() && form.rhymed()) notes.add("every rhyme in place " + YES);
        if (repaired > 0) notes.add(repaired + (repaired == 1 ? " line" : " lines") + " rewritten for the rhyme");
        if (written.size() < form.sections().stream().filter(x -> x.repeats() < 0).count()) {
            notes.add("shorter than the form " + SLANT);
            score -= 3;
        }
        return new Suggestion(title, out, notes, score, instruction(prompt));
    }

    // -------------------------------------------------------------------------
    // Words, ideas, titles, answers

    /** Words to use instead of one, in its line. */
    public List<Word> words(String poemText, String line, String word, String how, Listener listener,
                            BooleanSupplier cancelled) throws IOException {
        int syllables = checks.syllables(word);
        String reply = ask(Prompts.words(poemText, line, word, syllables, how), LIST, listener, cancelled);
        List<Word> out = new ArrayList<>();
        for (String item : Cleanup.items(reply, 14)) {
            String w = item.replaceAll("[.\"“”]", "").strip();
            if (w.isEmpty() || w.equalsIgnoreCase(word) || w.split(" ").length > 3) continue;
            out.add(new Word(matchCase(w, word), checks.syllables(w)));
        }
        return out;
    }

    /** A list: images, metaphors, opening lines... about a topic. */
    public List<String> ideas(String topic, String kind, String poemText, Listener listener, BooleanSupplier cancelled)
            throws IOException {
        return Cleanup.items(ask(Prompts.ideas(topic, kind, poemText), LIST, listener, cancelled), 10);
    }

    public List<String> titles(String poemText, Listener listener, BooleanSupplier cancelled) throws IOException {
        List<String> out = new ArrayList<>();
        for (String t : Cleanup.items(ask(Prompts.titles(poemText), LIST, listener, cancelled), 10)) {
            out.add(t.replaceAll("^[\"“]|[\"”]$", ""));
        }
        return out;
    }

    /**
     * A short list for the poet to pick from, by {@link Prompts#options}.
     * The listener sees the reply as it's written, so items can be shown
     * as they come.
     */
    public List<String> options(String ask, String poemText, int most, Listener listener, BooleanSupplier cancelled)
            throws IOException {
        return Cleanup.items(ask(Prompts.options(ask, poemText), Options.of(1.0, 200), listener, cancelled), most);
    }

    /** The devices the model finds in a poem, as written ({@link Reading#parse} reads them). */
    public String analyse(String poemText, Listener listener, BooleanSupplier cancelled) throws IOException {
        return ask(Prompts.analyse(poemText), Options.of(0.3, 700), listener, cancelled);
    }

    /** What the poem is about, its themes, tone, mood, sentiment and movement, a line each. */
    public String explain(String poemText, Listener listener, BooleanSupplier cancelled) throws IOException {
        return ask(Prompts.explain(poemText), Options.of(0.4, 360), listener, cancelled);
    }

    /** An answer to a question about the poem. */
    public String answer(String poemText, String question, Listener listener, BooleanSupplier cancelled) throws IOException {
        return Cleanup.prose(ask(Prompts.answer(poemText, question), ANSWER, listener, cancelled));
    }

    // -------------------------------------------------------------------------
    // Checking

    private record Judged(double score, String problem, List<Integer> syllables, int exact, int slant, int missing) {}

    private Suggestion judgeLine(String line, PoemShape.Expect expect, Set<String> existing, String asked) {
        List<String> notes = new ArrayList<>();
        if (line.isBlank()) return new Suggestion(null, List.of(), List.of("nothing came back " + NO), -100, asked);
        double score = 0;
        int syllables = checks.syllables(line);
        if (expect.syllables() > 0) {
            int off = Math.abs(syllables - expect.syllables());
            notes.add(syllables + " syllables" + (off == 0 ? " " + YES : off == 1 ? " " + SLANT : " (" + expect.syllables() + " wanted) " + NO));
            score -= 0.6 * off;
        } else {
            notes.add(syllables + " syllables");
        }
        if (expect.rhymesWith() != null) {
            Rhymes r = checks.rhymes(line, expect.rhymesWith(), expect.rhymePhonemes());
            String end = checks.endWord(line);
            switch (r) {
                case EXACT -> { notes.add(end + " rhymes with " + expect.rhymesWith() + " " + YES); score += 3; }
                case SLANT -> { notes.add(end + " slant-rhymes with " + expect.rhymesWith() + " " + SLANT); score += 1.5; }
                default -> { notes.add(end + " doesn't rhyme with " + expect.rhymesWith() + " " + NO); score -= 2; }
            }
        }
        if (expect.meter() != null) {
            String meter = checks.meter(line);
            if (expect.meter().equals(meter)) { notes.add(meter + " " + YES); score += 1; }
        }
        if (existing.contains(normal(line))) { notes.add("already in the poem " + NO); score -= 10; }
        if (line.split("\\s+").length < 3) score -= 2;
        return new Suggestion(null, List.of(line), notes, score, asked);
    }

    private Suggestion stanzaFrom(String reply, List<Form.Line> form, String label, Set<String> existing, String asked,
                                  Listener listener, BooleanSupplier cancelled) throws IOException {
        List<List<String>> groups = Cleanup.stanzas(reply);
        List<String> lines = new ArrayList<>();
        for (List<String> g : groups) {
            for (String l : g) if (!l.startsWith("[")) lines.add(l);
            if (lines.size() >= form.size()) break;
        }
        // A small model sometimes runs on: keep the stanza's length.
        if (lines.size() > form.size() + 1) lines = new ArrayList<>(lines.subList(0, form.size()));
        int repaired = 0;
        if (!cancelled.getAsBoolean()) {
            listener.writing(String.join("\n", lines) + "\n\n(checking the rhymes...)");
            repaired = repair(lines, form, new int[]{REPAIRS}, cancelled);
        }
        Judged j = judgeStanza(lines, form);
        List<String> notes = new ArrayList<>();
        if (form.stream().anyMatch(l -> l.rhyme() != ' ')) {
            notes.add(j.problem == null ? "rhymes " + Form.scheme(form) + " " + YES : j.problem);
        }
        notes.add(syllableNote(j.syllables) + " syllables");
        if (lines.size() != form.size()) notes.add(lines.size() + " lines (" + form.size() + " asked) " + SLANT);
        if (repaired > 0) notes.add(repaired + (repaired == 1 ? " line" : " lines") + " rewritten for the rhyme");
        double score = j.score - 2 * Math.abs(lines.size() - form.size());
        for (String l : lines) if (existing.contains(normal(l))) { score -= 5; notes.add("repeats a line of the poem " + NO); break; }

        List<String> out = new ArrayList<>();
        if (label != null) out.add(label);
        out.addAll(lines);
        return new Suggestion(null, out, notes, score, asked);
    }

    /** How the lines keep a form's rhymes and lengths. */
    private Judged judgeStanza(List<String> lines, List<Form.Line> form) {
        double score = 0;
        int exact = 0, slant = 0, missing = 0;
        String problem = null;
        List<Integer> syllables = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            int n = checks.syllables(lines.get(i));
            syllables.add(n);
            if (i >= form.size()) continue;
            Form.Line want = form.get(i);
            if (want.syllables() > 0) score -= 0.4 * Math.abs(n - want.syllables());
            int anchor = anchor(form, i);
            if (anchor < 0 || anchor >= lines.size()) continue;
            String word = checks.endWord(lines.get(anchor));
            switch (checks.rhymes(lines.get(i), word, checks.endPhonemes(lines.get(anchor)))) {
                case EXACT -> { exact++; score += 3; }
                case SLANT -> {
                    slant++;
                    score += 1.5;
                    if (problem == null) problem = "line " + (i + 1) + " only slant-rhymes with line " + (anchor + 1) + " " + SLANT;
                }
                default -> {
                    missing++;
                    score -= 3;
                    problem = "line " + (i + 1) + " doesn't rhyme with line " + (anchor + 1) + " " + NO;
                }
            }
        }
        return new Judged(score, problem, syllables, exact, slant, missing);
    }

    /** The earlier line a line should rhyme with, by the form's letters, or -1. */
    private static int anchor(List<Form.Line> form, int i) {
        char letter = form.get(i).rhyme();
        if (letter == ' ') return -1;
        for (int j = 0; j < i; j++) if (form.get(j).rhyme() == letter) return j;
        return -1;
    }

    /**
     * Sends back each line that misses its rhyme, once, to be rewritten
     * with a rhyme to choose from; keeps the new one if it rhymes.
     *
     * @return how many lines were mended
     */
    int repair(List<String> lines, List<Form.Line> form, int[] budget, BooleanSupplier cancelled) throws IOException {
        int mended = 0;
        for (int i = 0; i < Math.min(lines.size(), form.size()); i++) {
            int anchor = anchor(form, i);
            if (anchor < 0 || anchor >= lines.size() || budget[0] <= 0 || cancelled.getAsBoolean()) continue;
            String word = checks.endWord(lines.get(anchor));
            List<String> sounds = checks.endPhonemes(lines.get(anchor));
            if (checks.rhymes(lines.get(i), word, sounds) != Rhymes.NO) continue;
            budget[0]--;
            List<String> hints = checks.rhymesFor(word, sounds, HINTS, random);
            String prompt = Prompts.repairLine(lines, i, word, hints, form.get(i).syllables());
            String fixed = Cleanup.line(ask(prompt, REPAIR, soFar -> { }, cancelled));
            if (!fixed.isBlank() && checks.rhymes(fixed, word, sounds) != Rhymes.NO) {
                lines.set(i, fixed);
                mended++;
            }
        }
        return mended;
    }

    // -------------------------------------------------------------------------

    private String ask(String prompt, Options options, Listener listener, BooleanSupplier cancelled) throws IOException {
        StringBuilder soFar = new StringBuilder();
        return chat.reply(List.of(Message.user(prompt)), options, piece -> {
            soFar.append(piece);
            listener.writing(soFar.toString());
        }, cancelled);
    }

    /** The instruction part of a prompt, without the voice and the poem, to show what was asked. */
    static String instruction(String prompt) {
        int end = prompt.lastIndexOf("</poem>");
        String rest = end >= 0 ? prompt.substring(end + "</poem>".length()) : prompt.substring(Prompts.VOICE.length());
        return rest.strip();
    }

    private static Set<String> existing(PoemShape shape) {
        Set<String> lines = new HashSet<>();
        for (PoemShape.Line l : shape.lines()) lines.add(normal(l.text()));
        return lines;
    }

    private static String normal(String line) {
        return line.toLowerCase(Locale.ROOT).replaceAll("[^a-z' ]", "").replaceAll("\\s+", " ").strip();
    }

    private static String syllableNote(List<Integer> syllables) {
        StringBuilder s = new StringBuilder();
        for (int n : syllables) s.append(s.isEmpty() ? "" : " · ").append(n);
        return s.toString();
    }

    private static String matchCase(String word, String like) {
        if (!like.isEmpty() && Character.isUpperCase(like.charAt(0)) && !word.isEmpty()) {
            return Character.toUpperCase(word.charAt(0)) + word.substring(1);
        }
        return word;
    }
}
