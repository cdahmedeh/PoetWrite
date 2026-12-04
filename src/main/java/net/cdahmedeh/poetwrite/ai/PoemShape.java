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

import net.cdahmedeh.poetwrite.analysis.PoemAnalysis;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.LineAnalysis;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.WordAnalysis;
import net.cdahmedeh.poetwrite.analysis.RhymeMatcher;
import net.cdahmedeh.poetwrite.generate.WordBank;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A poem as the assistant sees it: its stanzas and section titles, and for
 * each line its syllables, rhyme letter (within its stanza: ABAB), meter
 * and last word. From PoetWrite's own analysis, so what the model is told
 * about the poem is what the gutter shows.
 *
 * It also works out what a new line or stanza should be like ({@link
 * #nextLine}, {@link #nextStanza}), and what's out of step ({@link
 * #problems}): a line that misses the rhyme its stanza's pattern calls for,
 * one much longer or shorter than its place, one that breaks the meter.
 */
public record PoemShape(List<Stanza> stanzas) {

    /**
     * A line of the poem.
     *
     * @param index      its line in the document, counting from 0
     * @param rhyme      its letter within its stanza, or ' ' in an unrhymed stanza
     * @param endPhonemes its last word's sounds, or empty
     */
    public record Line(String text, int index, int number, int syllables, char rhyme, String meter, String endWord,
                       List<String> endPhonemes) {}

    /** A stanza, with its title ("Chorus") if a [note] names it. */
    public record Stanza(String title, List<Line> lines) {
        public String scheme() {
            StringBuilder s = new StringBuilder();
            for (Line l : lines) s.append(l.rhyme() == ' ' ? '-' : l.rhyme());
            return s.toString();
        }

        public boolean rhymed() {
            return lines.stream().anyMatch(l -> l.rhyme() != ' ');
        }

        /** Its shape, as a form's lines. */
        public List<Form.Line> form() {
            List<Form.Line> out = new ArrayList<>();
            for (Line l : lines) out.add(new Form.Line(l.syllables(), l.rhyme(), l.meter()));
            return out;
        }

        public String text() {
            StringBuilder out = new StringBuilder();
            if (title != null) out.append('[').append(title).append("]\n");
            for (Line l : lines) out.append(l.text().strip()).append('\n');
            return out.toString().strip();
        }
    }

    /**
     * What a new line should be like.
     *
     * @param syllables   about how many, or 0
     * @param rhymesWith  the word it should rhyme with, or null
     * @param partner     the line it rhymes with, or null
     * @param meter       its meter, or null
     */
    public record Expect(int syllables, String rhymesWith, List<String> rhymePhonemes, Line partner, String meter) {
        public static Expect free() {
            return new Expect(0, null, List.of(), null, null);
        }
    }

    /** Something out of step, and what the line should be instead. */
    public record Problem(Line line, String says, Expect fix) {}

    public PoemShape {
        stanzas = List.copyOf(stanzas);
    }

    public static PoemShape of(PoemAnalysis analysis) {
        Map<Integer, List<LineAnalysis>> byStanza = new LinkedHashMap<>();
        Map<Integer, List<Integer>> indexes = new HashMap<>();
        Map<Integer, String> titles = new HashMap<>();
        List<LineAnalysis> all = analysis.lines();
        for (int i = 0; i < all.size(); i++) {
            LineAnalysis line = all.get(i);
            if (!line.words().isEmpty() && line.stanza() != null) {
                byStanza.computeIfAbsent(line.stanza().number(), k -> new ArrayList<>()).add(line);
                indexes.computeIfAbsent(line.stanza().number(), k -> new ArrayList<>()).add(i);
                titles.putIfAbsent(line.stanza().number(), line.stanza().title());
            }
        }
        List<Stanza> stanzas = new ArrayList<>();
        for (Map.Entry<Integer, List<LineAnalysis>> e : byStanza.entrySet()) {
            stanzas.add(stanza(titles.get(e.getKey()), e.getValue(), indexes.get(e.getKey())));
        }
        return new PoemShape(stanzas);
    }

    /**
     * A stanza's lines, with rhyme letters of their own: each line takes the
     * letter of the first line above it in the stanza it rhymes with
     * exactly, else (among lines with no exact rhyme) one it slant-rhymes
     * with, else a new letter. The
     * gutter's letters run across the whole poem and give slant rhymes the
     * same letter as exact ones ("rain", "flame", "again", "name" are all
     * A there), which would describe an ABAB stanza to the model as AAAA.
     */
    private static Stanza stanza(String title, List<LineAnalysis> lines, List<Integer> indexes) {
        List<List<String>> sounds = new ArrayList<>();
        for (LineAnalysis l : lines) {
            List<String> p = l.words().get(l.words().size() - 1).phonemes();
            sounds.add(p == null ? List.of() : p);
        }
        // Exact rhymes first; then lines left on their own pair up by slant rhyme.
        int n = lines.size();
        int[] partner = new int[n];
        java.util.Arrays.fill(partner, -1);
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < n; i++) {
                if (partner[i] >= 0 || (pass == 1 && isPartnered(partner, i))) continue;
                for (int j = 0; j < i; j++) {
                    if (pass == 1 && (partner[j] >= 0 || isPartnered(partner, j))) continue;
                    if (sounds.get(i).isEmpty() || sounds.get(j).isEmpty()
                            || lastWord(lines.get(i)).equalsIgnoreCase(lastWord(lines.get(j)))) continue;
                    // Exact: the same sounds from the last stressed vowel ("flame", "name").
                    // The matcher's own exact is looser ("rain" and "flame"), so it only
                    // pairs lines left over.
                    boolean fits = pass == 0
                            ? java.util.Objects.equals(WordBank.rhyme(sounds.get(j)), WordBank.rhyme(sounds.get(i)))
                            : RhymeMatcher.compare(sounds.get(j), sounds.get(i)).kind() != RhymeMatcher.Kind.NONE
                              && RhymeMatcher.compare(sounds.get(j), sounds.get(i)).kind() != RhymeMatcher.Kind.ENDING;
                    if (fits) {
                        partner[i] = j;
                        break;
                    }
                }
            }
        }
        char[] letters = new char[n];
        char next = 'A';
        boolean repeated = false;
        for (int i = 0; i < n; i++) {
            if (partner[i] >= 0) {
                letters[i] = letters[partner[i]];
                repeated = true;
            } else {
                letters[i] = next++;
            }
        }
        List<Line> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            LineAnalysis l = lines.get(i);
            out.add(new Line(l.text(), indexes.get(i), l.number(), l.syllables(), repeated ? letters[i] : ' ',
                    l.meter() != null ? l.meter().name() : null, lastWord(l), sounds.get(i)));
        }
        return new Stanza(title, out);
    }

    /** Whether a later line already rhymes with line j. */
    private static boolean isPartnered(int[] partner, int j) {
        for (int p : partner) if (p == j) return true;
        return false;
    }

    private static String lastWord(LineAnalysis line) {
        return line.words().get(line.words().size() - 1).text();
    }

    private static String plain(String letter) {
        return letter.replaceAll("[^A-Za-z]", "");
    }

    // -------------------------------------------------------------------------

    public boolean isEmpty() {
        return stanzas.isEmpty();
    }

    public List<Line> lines() {
        List<Line> all = new ArrayList<>();
        for (Stanza s : stanzas) all.addAll(s.lines());
        return all;
    }

    /** Whether most stanzas rhyme. */
    public boolean rhymed() {
        long rhymed = stanzas.stream().filter(s -> s.lines().size() > 1 && s.rhymed()).count();
        long multi = stanzas.stream().filter(s -> s.lines().size() > 1).count();
        return multi > 0 && rhymed * 2 >= multi;
    }

    /** Whether it's laid out like a song, with [Verse] and [Chorus] titles. */
    public boolean songLike() {
        return stanzas.stream().anyMatch(s -> s.title() != null);
    }

    /** The chorus, if a stanza is titled one. */
    public Stanza chorus() {
        for (Stanza s : stanzas) if (s.title() != null && s.title().toLowerCase().contains("chorus")) return s;
        return null;
    }

    /** The meter most lines are in, if more than half are; else null. */
    public String meter() {
        Map<String, Integer> counts = new HashMap<>();
        List<Line> all = lines();
        for (Line l : all) if (l.meter() != null) counts.merge(l.meter(), 1, Integer::sum);
        for (Map.Entry<String, Integer> e : counts.entrySet()) if (e.getValue() * 2 > all.size()) return e.getKey();
        return null;
    }

    /** The median line length, in syllables. */
    public int typicalSyllables() {
        List<Integer> counts = new ArrayList<>();
        for (Line l : lines()) counts.add(l.syllables());
        if (counts.isEmpty()) return 0;
        counts.sort(Integer::compare);
        return counts.get(counts.size() / 2);
    }

    /** The poem as plain text, stanzas apart, titles in brackets. */
    public String text() {
        List<String> parts = new ArrayList<>();
        for (Stanza s : stanzas) parts.add(s.text());
        return String.join("\n\n", parts);
    }

    /** The poem's shape in plain words, for the model. */
    public String describe() {
        if (stanzas.isEmpty()) return "";
        StringBuilder out = new StringBuilder();
        out.append(stanzas.size() == 1 ? "1 stanza" : stanzas.size() + " stanzas").append(" so far. ");
        Stanza first = stanzas.get(0);
        boolean alike = stanzas.stream().allMatch(s -> s.lines().size() == first.lines().size() && s.scheme().equals(first.scheme()));
        if (!rhymed()) {
            out.append("It's free verse: it doesn't rhyme");
            out.append(meter() == null ? " or keep a set meter. " : ". ");
        } else if (alike) {
            out.append("Each stanza has ").append(Form.describeLines(first.form())).append(' ');
        } else {
            for (int i = 0; i < Math.min(stanzas.size(), 6); i++) {
                Stanza s = stanzas.get(i);
                out.append(s.title() != null ? "[" + s.title() + "]" : "Stanza " + (i + 1)).append(": ")
                        .append(Form.describeLines(s.form())).append(' ');
            }
        }
        int typical = typicalSyllables();
        if (typical > 0) out.append("Lines are mostly about ").append(typical).append(" syllables. ");
        String meter = meter();
        if (meter != null) out.append("Most lines are in ").append(meter).append(". ");
        if (songLike()) out.append("It's laid out as a song, with sections in brackets like [Verse] and [Chorus]. ");
        return out.toString().strip();
    }

    // -------------------------------------------------------------------------
    // What comes next

    /** The stanza before {@code at}, of the same kind, longer than {@code have} lines. */
    private Stanza templateFor(int at, int have) {
        Stanza current = stanzas.get(at);
        for (int i = at - 1; i >= 0; i--) {
            Stanza s = stanzas.get(i);
            boolean sameKind = current.title() == null || s.title() == null || kind(s.title()).equals(kind(current.title()));
            if (s.lines().size() > have && sameKind) return s;
        }
        // The first stanza: by the pattern of its own later lines, if they rhyme.
        if (current.lines().size() > have && current.rhymed() && have >= 2) return current;
        return null;
    }

    private static String kind(String title) {
        String t = title.toLowerCase();
        return t.contains("chorus") ? "chorus" : t.contains("bridge") ? "bridge" : "verse";
    }

    /** What a line after the last of stanza {@code at} should be like. */
    public Expect nextLine(int at) {
        if (stanzas.isEmpty()) return Expect.free();
        at = Math.min(at, stanzas.size() - 1);
        return nextLine(at, stanzas.get(at).lines().size());
    }

    /**
     * What a line after the first {@code k} lines of stanza {@code at}
     * should be like: going by those lines only, as a line put in the
     * middle of a stanza follows the ones above it.
     */
    public Expect nextLine(int at, int k) {
        if (stanzas.isEmpty()) return Expect.free();
        at = Math.min(at, stanzas.size() - 1);
        Stanza whole = stanzas.get(at);
        k = Math.max(0, Math.min(k, whole.lines().size()));
        Stanza current = new Stanza(whole.title(), whole.lines().subList(0, k));
        Stanza template = templateFor(at, k);
        int syllables = typicalOf(k > 0 ? current : whole);
        String meter = meter();
        Line partner = null;

        // A stanza that's already as long as the poem's usual stanza starts
        // its pattern over: a fifth line after ABAB begins a new A.
        Stanza usual = usualStanza();
        if (template == null && usual != null && usual.lines().size() >= 2 && k >= usual.lines().size()) {
            int size = usual.lines().size();
            int p = k % size;
            Line model = usual.lines().get(p);
            syllables = model.syllables() > 0 ? model.syllables() : syllables;
            if (model.rhyme() != ' ') {
                for (int j = 0; j < p; j++) {
                    if (usual.lines().get(j).rhyme() == model.rhyme()) partner = current.lines().get(k - p + j);
                }
            }
            if (partner == null) return new Expect(syllables, null, List.of(), null, meter);
            return new Expect(syllables, partner.endWord(), partner.endPhonemes(), partner, meter);
        }

        if (template != null) {
            Line model = template.lines().get(k);
            syllables = model.syllables();
            meter = model.meter() != null ? model.meter() : meter;
            if (model.rhyme() != ' ') {
                for (int j = 0; j < k; j++) {
                    if (template.lines().get(j).rhyme() == model.rhyme()) partner = current.lines().get(j);
                }
            }
        } else if (rhymed() && current.rhymed() && k >= 1) {
            List<Line> ls = current.lines();
            boolean couplets = k >= 2 && ls.get(0).rhyme() == ls.get(1).rhyme();
            if (couplets) {
                if (k % 2 == 1) partner = ls.get(k - 1);
            } else if (k >= 2) {
                partner = ls.get(k - 2);
            }
        }
        if (partner == null) return new Expect(syllables, null, List.of(), null, meter);
        return new Expect(syllables, partner.endWord(), partner.endPhonemes(), partner, meter);
    }

    /**
     * The next {@code n} lines after the first {@code k} lines of stanza
     * {@code at}, going on with the poem's pattern.
     *
     * @param lines      their lengths, meters and rhyme letters among
     *                   themselves (a new line that rhymes with another new
     *                   line shares its letter)
     * @param rhymesWith for a new line that should rhyme with a line already
     *                   written, by its place among the new lines: that line
     */
    public record Continuation(List<Form.Line> lines, Map<Integer, Line> rhymesWith) {}

    public Continuation nextLines(int at, int k, int n) {
        List<Form.Line> out = new ArrayList<>();
        Map<Integer, Line> rhymesWith = new HashMap<>();
        if (stanzas.isEmpty() || n <= 0) return new Continuation(out, rhymesWith);
        at = Math.min(at, stanzas.size() - 1);
        Stanza whole = stanzas.get(at);
        k = Math.max(0, Math.min(k, whole.lines().size()));
        Stanza pattern = templateFor(at, k);
        if (pattern == null) pattern = usualStanza();
        String meter = meter();
        if (pattern == null || pattern.lines().size() < 2) {
            Expect first = nextLine(at, k);
            for (int j = 0; j < n; j++) out.add(new Form.Line(j == 0 ? first.syllables() : typicalSyllables(), ' ', meter));
            if (first.partner() != null) rhymesWith.put(0, first.partner());
            return new Continuation(out, rhymesWith);
        }
        int size = pattern.lines().size();
        char[] letters = new char[n];
        java.util.Arrays.fill(letters, ' ');
        char next = 'A';
        // The rhymes first, as a later line can give an earlier one its letter...
        for (int j = 0; j < n; j++) {
            int position = k + j, p = position % size;
            Line model = pattern.lines().get(p);
            if (model.rhyme() != ' ') {
                for (int q = 0; q < p; q++) {
                    if (pattern.lines().get(q).rhyme() != model.rhyme()) continue;
                    int partner = position - (p - q);
                    if (partner < k && partner >= 0) {
                        rhymesWith.put(j, whole.lines().get(partner));
                    } else if (partner >= k) {
                        int other = partner - k;
                        if (letters[other] == ' ') letters[other] = next++;
                        letters[j] = letters[other];
                    }
                }
            }
        }
        // ...then the lines.
        for (int j = 0; j < n; j++) {
            Line model = pattern.lines().get((k + j) % size);
            out.add(new Form.Line(model.syllables() > 0 ? model.syllables() : typicalSyllables(), letters[j],
                    model.meter() != null ? model.meter() : meter));
        }
        return new Continuation(out, rhymesWith);
    }

    /**
     * The poem's most common stanza, by size and pattern, or null. On a tie,
     * the earliest: the last stanza is often the one still being written.
     */
    private Stanza usualStanza() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        Map<String, Stanza> examples = new HashMap<>();
        for (Stanza st : stanzas) {
            String key = st.lines().size() + st.scheme();
            counts.merge(key, 1, Integer::sum);
            examples.putIfAbsent(key, st);
        }
        Stanza best = null;
        int most = 0;
        for (Map.Entry<String, Integer> e : counts.entrySet()) if (e.getValue() > most) { most = e.getValue(); best = examples.get(e.getKey()); }
        return best;
    }

    /** The shape a new stanza after stanza {@code after} should have, from the one before. */
    public List<Form.Line> nextStanza(int after) {
        if (stanzas.isEmpty()) return List.of();
        // The most common size and pattern, or the last stanza's.
        Map<String, Integer> counts = new HashMap<>();
        Map<String, Stanza> examples = new HashMap<>();
        for (Stanza s : stanzas) {
            if (s.title() != null && s.title().toLowerCase().contains("chorus")) continue;
            String key = s.lines().size() + s.scheme();
            counts.merge(key, 1, Integer::sum);
            examples.putIfAbsent(key, s);
        }
        Stanza best = stanzas.get(Math.min(after, stanzas.size() - 1));
        int most = 0;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (e.getValue() > most) { most = e.getValue(); best = examples.get(e.getKey()); }
        }
        return best.form();
    }

    // -------------------------------------------------------------------------
    // What's out of step

    /** Lines that miss their pattern's rhyme, length or meter. */
    public List<Problem> problems() {
        List<Problem> problems = new ArrayList<>();
        String meter = meter();
        for (int s = 0; s < stanzas.size(); s++) {
            Stanza stanza = stanzas.get(s);
            Stanza pattern = patternFor(s);
            int typical = typicalOf(pattern != null ? pattern : stanza);
            for (int i = 0; i < stanza.lines().size(); i++) {
                Line line = stanza.lines().get(i);
                // Rhyme: the pattern pairs this line with an earlier one it doesn't rhyme with.
                if (pattern != null && i < pattern.lines().size() && pattern.lines().get(i).rhyme() != ' ') {
                    for (int j = 0; j < i; j++) {
                        if (pattern.lines().get(j).rhyme() != pattern.lines().get(i).rhyme()) continue;
                        Line partner = stanza.lines().get(j);
                        if (!rhymes(line.endPhonemes(), partner.endPhonemes())) {
                            problems.add(new Problem(line, "line " + line.number() + " doesn't rhyme with line " + partner.number()
                                    + " (" + partner.endWord() + ")",
                                    new Expect(line.syllables(), partner.endWord(), partner.endPhonemes(), partner, line.meter())));
                        }
                        break;
                    }
                }
                // Length: far off its place's.
                int expected = pattern != null && i < pattern.lines().size() ? pattern.lines().get(i).syllables() : typical;
                if (expected > 0 && Math.abs(line.syllables() - expected) >= 3) {
                    problems.add(new Problem(line, "line " + line.number() + " has " + line.syllables()
                            + " syllables where its place has about " + expected, new Expect(expected, null, List.of(), null, meter)));
                }
                // Meter: the poem keeps one and this line doesn't.
                if (meter != null && !meter.equals(line.meter()) && Math.abs(line.syllables() - expected) < 3) {
                    problems.add(new Problem(line, "line " + line.number() + " breaks the " + meter,
                            new Expect(line.syllables(), null, List.of(), null, meter)));
                }
            }
        }
        return problems;
    }

    /** The pattern stanza {@code s} should follow: the most common among stanzas its size, if it rhymes. */
    private Stanza patternFor(int s) {
        Stanza stanza = stanzas.get(s);
        Map<String, Integer> counts = new HashMap<>();
        Map<String, Stanza> examples = new HashMap<>();
        for (Stanza other : stanzas) {
            if (other.lines().size() != stanza.lines().size() || !other.rhymed()) continue;
            counts.merge(other.scheme(), 1, Integer::sum);
            examples.putIfAbsent(other.scheme(), other);
        }
        String best = null;
        int most = 1;
        for (Map.Entry<String, Integer> e : counts.entrySet()) if (e.getValue() > most) { most = e.getValue(); best = e.getKey(); }
        return best == null ? null : examples.get(best);
    }

    private static int typicalOf(Stanza stanza) {
        List<Integer> counts = new ArrayList<>();
        for (Line l : stanza.lines()) counts.add(l.syllables());
        if (counts.isEmpty()) return 0;
        counts.sort(Integer::compare);
        return counts.get(counts.size() / 2);
    }

    static boolean rhymes(List<String> a, List<String> b) {
        if (a.isEmpty() || b.isEmpty()) return true;     // can't tell: don't call it a problem
        RhymeMatcher.Kind kind = RhymeMatcher.compare(a, b).kind();
        return kind != RhymeMatcher.Kind.NONE;
    }
}
