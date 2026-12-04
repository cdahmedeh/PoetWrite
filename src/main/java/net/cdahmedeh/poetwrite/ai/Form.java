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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A poem's intended shape: its sections, each line's length, rhyme letter
 * and meter. Used twice: described to the model in plain words ("4 lines
 * rhyming ABAB: line 1 with line 3, line 2 with line 4"), and to check what
 * comes back, so lines that miss a rhyme can be rewritten.
 *
 * Made from a preset ({@link #PRESETS}), from what someone typed ({@link
 * #parse}: "free verse with chorus and rhyming scheme aabb"), or from a
 * stanza of the poem itself.
 */
public record Form(String name, List<Section> sections, String extra) {

    /**
     * One line: its syllables (0 for any), rhyme letter (' ' for none) and
     * meter name ("iambic tetrameter", or null).
     */
    public record Line(int syllables, char rhyme, String meter) {
        public static Line free() { return new Line(0, ' ', null); }
    }

    /**
     * A stanza or a song's section.
     *
     * @param title    its label, "[Chorus]", or null
     * @param repeats  the index of an earlier section it repeats word for word (a chorus), or -1
     */
    public record Section(String title, List<Line> lines, int repeats) {}

    public Form {
        sections = List.copyOf(sections);
    }

    public int lineCount() {
        return sections.stream().mapToInt(s -> s.lines().size()).sum();
    }

    // Forms whose length is part of what they are.
    private static final java.util.Set<String> FIXED = java.util.Set.of("sonnet", "haiku", "limerick");

    /** Whether the form sets its own length, as a sonnet's 14 lines do. */
    public boolean fixedLength() {
        return FIXED.contains(name);
    }

    /** How many stanzas it has, not counting repeated choruses. */
    public int stanzaCount() {
        return (int) sections.stream().filter(s -> s.repeats() < 0).count();
    }

    /** How many lines its stanzas usually have. */
    public int stanzaLines() {
        return sections.isEmpty() ? 0 : sections.get(0).lines().size();
    }

    /**
     * The same form with {@code count} stanzas: more copies of its stanza, or
     * fewer. A song keeps its chorus after each verse. A form with a fixed
     * length comes back as it is.
     */
    public Form withStanzas(int count) {
        if (fixedLength() || count < 1 || sections.isEmpty()) return this;
        List<Section> out = new ArrayList<>();
        Section chorus = sections.stream().filter(s -> s.title() != null && s.title().toLowerCase(Locale.ROOT).contains("chorus"))
                .findFirst().orElse(null);
        if (chorus != null) {
            Section verse = sections.get(0);
            int chorusAt = -1;
            for (int v = 0; v < count; v++) {
                out.add(new Section(verse.title() == null ? null : "[Verse " + (v + 1) + "]", verse.lines(), -1));
                if (chorusAt < 0) {
                    chorusAt = out.size();
                    out.add(new Section(chorus.title(), chorus.lines(), -1));
                } else {
                    out.add(new Section(chorus.title(), chorus.lines(), chorusAt));
                }
            }
            return new Form(name, out, extra);
        }
        for (int i = 0; i < count; i++) {
            Section model = sections.get(Math.min(i, sections.size() - 1));
            out.add(new Section(model.title(), model.lines(), -1));
        }
        return new Form(name, out, extra);
    }

    public boolean rhymed() {
        return sections.stream().flatMap(s -> s.lines().stream()).anyMatch(l -> l.rhyme() != ' ');
    }

    /** A rhyme scheme as letters, "ABAB", "-" for an unrhymed line. */
    public static String scheme(List<Line> lines) {
        StringBuilder s = new StringBuilder();
        for (Line l : lines) s.append(l.rhyme() == ' ' ? '-' : l.rhyme());
        return s.toString();
    }

    // -------------------------------------------------------------------------
    // Describing it to the model

    /** The form in plain words, explicit enough for a small model to follow. */
    public String describe() {
        StringBuilder out = new StringBuilder();
        out.append(sections.size() == 1 ? "One stanza" : sections.size() + " stanzas").append(", ").append(lineCount()).append(" lines in all.\n");
        for (int i = 0; i < sections.size(); i++) {
            Section s = sections.get(i);
            out.append("- ").append(s.title() != null ? s.title() + " " : "Stanza " + (i + 1) + ": ");
            if (s.repeats() >= 0) {
                out.append("repeats ").append(label(s.repeats())).append(" word for word.\n");
                continue;
            }
            out.append(describeLines(s.lines())).append('\n');
        }
        if (extra != null && !extra.isBlank()) out.append(extra.strip()).append('\n');
        return out.toString().strip();
    }

    private String label(int index) {
        Section s = sections.get(index);
        return s.title() != null ? s.title() : "stanza " + (index + 1);
    }

    /** "4 lines rhyming ABAB (line 1 with line 3, line 2 with line 4), about 8 syllables each, iambic tetrameter." */
    public static String describeLines(List<Line> lines) {
        StringBuilder out = new StringBuilder();
        out.append(lines.size()).append(lines.size() == 1 ? " line" : " lines");
        String scheme = scheme(lines);
        if (lines.stream().anyMatch(l -> l.rhyme() != ' ')) {
            out.append(" rhyming ").append(scheme).append(" (").append(pairs(lines)).append(")");
        } else {
            out.append(", unrhymed");
        }
        int[] syllables = lines.stream().mapToInt(Line::syllables).toArray();
        boolean same = syllables.length > 0 && java.util.Arrays.stream(syllables).allMatch(n -> n == syllables[0]);
        if (syllables.length > 0 && syllables[0] > 0 && same) out.append(", about ").append(syllables[0]).append(" syllables a line");
        else if (java.util.Arrays.stream(syllables).anyMatch(n -> n > 0)) {
            out.append(", with ");
            for (int i = 0; i < syllables.length; i++) out.append(i > 0 ? (i == syllables.length - 1 ? " and " : ", ") : "").append(syllables[i]);
            out.append(" syllables");
        }
        String meter = lines.isEmpty() ? null : lines.get(0).meter();
        if (meter != null && lines.stream().allMatch(l -> meter.equals(l.meter()))) out.append(", in ").append(meter);
        return out.append('.').toString();
    }

    /** "line 1 with line 3, line 2 with line 4". */
    private static String pairs(List<Line> lines) {
        Map<Character, List<Integer>> groups = new LinkedHashMap<>();
        for (int i = 0; i < lines.size(); i++) {
            char r = lines.get(i).rhyme();
            if (r != ' ') groups.computeIfAbsent(r, k -> new ArrayList<>()).add(i + 1);
        }
        List<String> parts = new ArrayList<>();
        for (List<Integer> group : groups.values()) {
            if (group.size() < 2) continue;
            StringBuilder p = new StringBuilder("line " + group.get(0));
            for (int i = 1; i < group.size(); i++) p.append(i == group.size() - 1 ? " with line " : ", line ").append(group.get(i));
            parts.add(p.toString());
        }
        return parts.isEmpty() ? "no lines rhyme" : String.join(", ", parts);
    }

    // -------------------------------------------------------------------------
    // Presets

    /** Forms to suggest, each with what it is. */
    public static final List<Form> PRESETS = List.of(
            stanzas("free verse", 3, 5, "-----", 0, null, "No rhyme or set meter: let the sense and the breath decide where lines break."),
            stanzas("rhymed quatrains", 3, 4, "ABAB", 8, "iambic tetrameter", null),
            stanzas("couplets", 3, 4, "AABB", 8, null, null),
            stanzas("ballad", 3, 4, "ABCB", 0, null, "Alternate lines of 8 and 6 syllables, like a hymn or a folk song.")
                    .withSyllables(new int[]{8, 6, 8, 6}),
            sonnet(),
            new Form("haiku", List.of(new Section(null, List.of(new Line(5, ' ', null), new Line(7, ' ', null), new Line(5, ' ', null)), -1)),
                    "One clear moment from nature, in the present tense, with a turn or contrast in the last line."),
            new Form("limerick", List.of(new Section(null, List.of(new Line(8, 'A', null), new Line(8, 'A', null), new Line(5, 'B', null),
                    new Line(5, 'B', null), new Line(8, 'A', null)), -1)), "Bouncy and comic, with a twist in the last line."),
            song(),
            stanzas("tercets", 3, 3, "ABA", 0, null, null),
            new Form("prose poem", List.of(new Section(null, List.of(Line.free(), Line.free(), Line.free(), Line.free(), Line.free(), Line.free()), -1)),
                    "Write it as sentences that run on like prose, but with a poem's images and compression."),
            stanzas("ode", 3, 6, "ABABCC", 0, null, "A poem of praise, addressed directly to its subject."),
            stanzas("elegy", 4, 4, "-----", 0, null, "A poem of mourning that moves from grief toward some consolation."));

    private static Form stanzas(String name, int count, int lines, String scheme, int syllables, String meter, String extra) {
        List<Section> sections = new ArrayList<>();
        for (int s = 0; s < count; s++) {
            List<Line> ls = new ArrayList<>();
            for (int i = 0; i < lines; i++) {
                char letter = i < scheme.length() && scheme.charAt(i) != '-' ? scheme.charAt(i) : ' ';
                ls.add(new Line(syllables, letter, meter));
            }
            sections.add(new Section(null, ls, -1));
        }
        return new Form(name, sections, extra);
    }

    private Form withSyllables(int[] pattern) {
        List<Section> out = new ArrayList<>();
        for (Section s : sections) {
            List<Line> ls = new ArrayList<>();
            for (int i = 0; i < s.lines().size(); i++) {
                Line l = s.lines().get(i);
                ls.add(new Line(pattern[i % pattern.length], l.rhyme(), l.meter()));
            }
            out.add(new Section(s.title(), ls, s.repeats()));
        }
        return new Form(name, out, extra);
    }

    private static Form sonnet() {
        String meter = "iambic pentameter";
        List<Section> sections = new ArrayList<>();
        for (String scheme : new String[]{"ABAB", "CDCD", "EFEF", "GG"}) {
            List<Line> ls = new ArrayList<>();
            for (char c : scheme.toCharArray()) ls.add(new Line(10, c, meter));
            sections.add(new Section(null, ls, -1));
        }
        return new Form("sonnet", sections, "A Shakespearean sonnet: three quatrains that develop an idea, then a couplet that turns or resolves it.");
    }

    private static Form song() {
        return songWith("AABB", "ABAB", 0, "A song: verses that tell, a chorus that sums up the feeling and could be sung by a crowd.");
    }

    private static Form songWith(String verseScheme, String chorusScheme, int syllables, String extra) {
        List<Line> verse = new ArrayList<>(), chorus = new ArrayList<>();
        for (char c : verseScheme.toCharArray()) verse.add(new Line(syllables, c == '-' ? ' ' : c, null));
        for (char c : chorusScheme.toCharArray()) chorus.add(new Line(syllables, c == '-' ? ' ' : c, null));
        return new Form("song", List.of(new Section("[Verse 1]", verse, -1), new Section("[Chorus]", chorus, -1),
                new Section("[Verse 2]", verse, -1), new Section("[Chorus]", chorus, 1)), extra);
    }

    // -------------------------------------------------------------------------
    // Understanding what someone typed

    private static final Pattern SCHEME = Pattern.compile("\\b([a-hA-H]{2,8})\\b");
    private static final Pattern COUNT = Pattern.compile("\\b(\\d{1,2}|one|two|three|four|five|six|seven|eight)[ -](stanzas?|verses?|lines?|syllables?)\\b");
    private static final Map<String, Integer> NUMBERS = Map.of("one", 1, "two", 2, "three", 3, "four", 4, "five", 5,
            "six", 6, "seven", 7, "eight", 8);
    private static final Map<String, Integer> FEET = Map.of("dimeter", 2, "trimeter", 3, "tetrameter", 4, "pentameter", 5, "hexameter", 6);

    /**
     * What a typed form means, as well as it can be made out: a named form
     * (sonnet, haiku, limerick...), a rhyme scheme ("aabb"), a chorus,
     * counts ("3 stanzas", "6 lines", "8 syllables") and a meter ("iambic
     * pentameter"). Whatever was typed is also passed on to the model as
     * written.
     */
    public static Form parse(String typed) {
        String text = typed.toLowerCase(Locale.ROOT);
        Form base = null;
        for (Form preset : PRESETS) {
            if (Pattern.compile("\\b" + Pattern.quote(preset.name()) + "s?\\b").matcher(text).find()) base = preset;
        }
        if (base == null && text.contains("quatrain")) base = PRESETS.get(1);
        if (base == null && text.contains("couplet")) base = PRESETS.get(2);
        if (base == null && text.contains("tercet")) base = PRESETS.get(8);

        String scheme = null;
        Matcher m = SCHEME.matcher(typed);
        while (m.find()) {
            String candidate = m.group(1).toUpperCase(Locale.ROOT);
            if (isScheme(candidate)) { scheme = candidate; break; }
        }
        boolean chorus = text.contains("chorus") || text.contains("refrain") || text.contains("song");
        boolean free = text.contains("free verse") || text.contains("unrhymed") || text.contains("no rhyme");

        int stanzas = 0, lines = 0, syllables = 0;
        Matcher c = COUNT.matcher(text);
        while (c.find()) {
            int n = NUMBERS.containsKey(c.group(1)) ? NUMBERS.get(c.group(1)) : Integer.parseInt(c.group(1));
            String unit = c.group(2);
            if (unit.startsWith("stanza") || unit.startsWith("verse")) stanzas = n;
            else if (unit.startsWith("line")) lines = n;
            else syllables = n;
        }
        String meter = null;
        for (String foot : List.of("iambic", "trochaic", "anapestic", "dactylic")) {
            if (!text.contains(foot)) continue;
            for (Map.Entry<String, Integer> e : FEET.entrySet()) {
                if (text.contains(e.getKey())) {
                    meter = foot + " " + e.getKey();
                    if (syllables == 0) syllables = e.getValue() * (foot.equals("iambic") || foot.equals("trochaic") ? 2 : 3);
                }
            }
        }

        if (chorus && (base == null || !base.name().equals("song"))) {
            String verse = scheme != null ? scheme : free ? "----" : "AABB";
            String chorusScheme = scheme != null ? scheme : free ? "----" : "ABAB";
            base = songWith(verse, chorusScheme, syllables, null);
        } else if (base == null) {
            if (scheme != null || lines > 0) {
                String s = scheme != null ? scheme : "-".repeat(lines);
                base = stanzas("your form", stanzas > 0 ? stanzas : 3, s.length(), s, syllables, meter, null);
            } else {
                base = PRESETS.get(0);   // free verse
            }
        } else if (scheme != null && !base.name().equals("song")) {
            base = stanzas(base.name(), stanzas > 0 ? stanzas : base.sections().size(), scheme.length(), scheme,
                    syllables > 0 ? syllables : base.sections().get(0).lines().get(0).syllables(), meter, base.extra());
        } else if (stanzas > 0 && !base.name().equals("song") && !base.name().equals("sonnet")) {
            Section first = base.sections().get(0);
            base = stanzas(base.name(), stanzas, first.lines().size(), scheme(first.lines()), syllables > 0 ? syllables : first.lines().get(0).syllables(),
                    meter != null ? meter : first.lines().get(0).meter(), base.extra());
        }
        return new Form(base.name(), base.sections(), join(base.extra(), "They asked for: " + typed.strip()));
    }

    /** "ABAB", "AABB", "ABCB": starts with A, each new letter the next one. */
    static boolean isScheme(String letters) {
        char next = 'A';
        boolean repeats = false;
        for (char c : letters.toCharArray()) {
            if (c == next) next++;
            else if (c < next) repeats = true;
            else return false;
        }
        return repeats;
    }

    private static String join(String a, String b) {
        if (a == null || a.isBlank()) return b;
        return a + " " + b;
    }

    /** What was made of a typed form, to show: "song: [Verse 1] 4 lines AABB, [Chorus] 4 lines AABB...". */
    public String summary() {
        StringBuilder out = new StringBuilder(name).append(": ");
        List<String> parts = new ArrayList<>();
        for (Section s : sections) {
            String part = (s.title() != null ? s.title() + " " : "") + (s.repeats() >= 0 ? "repeated"
                    : s.lines().size() + " lines " + (rhymedLines(s.lines()) ? scheme(s.lines()) : "unrhymed"));
            parts.add(part);
        }
        // Stanzas all alike: "3 stanzas of 4 lines ABAB".
        boolean alike = sections.stream().allMatch(s -> s.title() == null && scheme(s.lines()).equals(scheme(sections.get(0).lines()))
                && s.lines().size() == sections.get(0).lines().size());
        if (alike && sections.size() > 1) {
            List<Line> first = sections.get(0).lines();
            out.append(sections.size()).append(" stanzas of ").append(first.size()).append(" lines ")
                    .append(rhymedLines(first) ? scheme(first) : "unrhymed");
        } else {
            out.append(String.join(", ", parts));
        }
        Line any = sections.get(0).lines().get(0);
        if (any.syllables() > 0) out.append(", about ").append(any.syllables()).append(" syllables a line");
        if (any.meter() != null) out.append(", ").append(any.meter());
        return out.toString();
    }

    private static boolean rhymedLines(List<Line> lines) {
        return lines.stream().anyMatch(l -> l.rhyme() != ' ');
    }
}
