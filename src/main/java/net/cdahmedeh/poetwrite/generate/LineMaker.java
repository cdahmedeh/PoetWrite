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


package net.cdahmedeh.poetwrite.generate;

import net.cdahmedeh.poetwrite.analysis.Meter.Scansion;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis;
import net.cdahmedeh.poetwrite.analysis.PoemAnalyzer;
import net.cdahmedeh.poetwrite.generate.LineGrammar.Mood;
import net.cdahmedeh.poetwrite.generate.LineGrammar.Slot;
import net.cdahmedeh.poetwrite.generate.LineGrammar.Tense;
import net.cdahmedeh.poetwrite.generate.WordBank.Entry;
import net.cdahmedeh.poetwrite.poem.PoemParser;
import net.cdahmedeh.poetwrite.pronunciation.Pronouncer;
import net.cdahmedeh.poetwrite.pronunciation.Pronunciation;
import net.cdahmedeh.poetwrite.search.WordFinder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Writes random lines: plans one with {@link LineGrammar}, then fills its
 * open slots from a {@link Vocabulary}, word by word from the left, to fit
 * a {@link Target}:
 * <ul>
 *   <li><b>syllables:</b> each word gets a share of what's left, so the
 *       line comes out exactly as long;</li>
 *   <li><b>meter:</b> a word of two or more syllables only goes where its
 *       stresses fall on the beats ("river", /x, starts on a beat). Then the
 *       line is scanned like any line of the poem, and kept only if it reads
 *       as the meter asked for;</li>
 *   <li><b>rhyme:</b> the last word rhymes exactly, and isn't one of the
 *       words to avoid (the one it rhymes with, or those used already);</li>
 *   <li><b>alliteration:</b> every filled word starts with the same sound;</li>
 *   <li><b>first letter:</b> the line starts with a letter, for acrostics.</li>
 * </ul>
 * A plan that can't be filled is dropped and another tried: generate and
 * test, a few hundred times at most, which takes milliseconds.
 */
public final class LineMaker {

    /** What a line has to fit. Build from {@link #free()}. */
    public record Target(int syllables, String pattern, String meterName, String rhyme, Set<String> avoid,
                         String startSound, Character firstLetter, Mood mood, Tense tense) {

        /** Any line of moderate length. */
        public static Target free() {
            return new Target(0, null, null, null, Set.of(), null, null, Mood.ANY, null);
        }

        public Target syllables(int n) {
            return new Target(n, pattern, meterName, rhyme, avoid, startSound, firstLetter, mood, tense);
        }

        /**
         * Exactly this stress pattern ("x/x/x/x/"), and scanning as this meter
         * ("iambic tetrameter"), or just the pattern if the name is null.
         */
        public Target meter(String pattern, String name) {
            return new Target(pattern.length(), pattern, name, rhyme, avoid, startSound, firstLetter, mood, tense);
        }

        public Target rhyme(String rhyme, Set<String> avoid) {
            return new Target(syllables, pattern, meterName, rhyme, Set.copyOf(avoid), startSound, firstLetter, mood, tense);
        }

        public Target alliterating(String sound) {
            return new Target(syllables, pattern, meterName, rhyme, avoid, sound, firstLetter, mood, tense);
        }

        public Target startingWith(char letter) {
            return new Target(syllables, pattern, meterName, rhyme, avoid, startSound, Character.toLowerCase(letter), mood, tense);
        }

        public Target mood(Mood mood) {
            return new Target(syllables, pattern, meterName, rhyme, avoid, startSound, firstLetter, mood, tense);
        }

        public Target tense(Tense tense) {
            return new Target(syllables, pattern, meterName, rhyme, avoid, startSound, firstLetter, mood, tense);
        }
    }

    /** A word of a made line: {@code tag} is the part of speech it filled, or null if the grammar wrote it. */
    public record Word(String text, String tag) {}

    /** A made line, with how it scans. */
    public record Line(String text, List<Word> words, int syllables, Scansion meter) {
        /** Its last word, lowercase, or "". */
        public String endWord() {
            for (int i = words.size() - 1; i >= 0; i--) {
                String w = words.get(i).text();
                if (Character.isLetter(w.charAt(0))) return w.toLowerCase(Locale.ROOT);
            }
            return "";
        }
    }

    // A line without a length to fit stays within these.
    private static final int FREE_MIN_SYLLABLES = 4;
    private static final int FREE_MAX_SYLLABLES = 12;
    private static final int MAX_WORD_SYLLABLES = 3;
    private static final int DEFAULT_ATTEMPTS = 400;

    private final Vocabulary words;
    private final Pronouncer pronouncer;
    private final Map<String, Pronunciation> written = new HashMap<>();

    public LineMaker(Vocabulary words, Pronouncer pronouncer) {
        this.words = words;
        this.pronouncer = pronouncer;
    }

    public Vocabulary vocabulary() {
        return words;
    }

    /** Up to {@code count} different lines that fit, fewer if they're hard to find. */
    public List<Line> make(Target target, Random random, int count) {
        return make(target, random, count, DEFAULT_ATTEMPTS);
    }

    public List<Line> make(Target target, Random random, int count, int attempts) {
        Map<String, Line> lines = new LinkedHashMap<>();
        for (int i = 0; i < attempts && lines.size() < count; i++) {
            Line line = attempt(target, random);
            if (line != null) lines.putIfAbsent(line.text().toLowerCase(Locale.ROOT), line);
        }
        return new ArrayList<>(lines.values());
    }

    /** One try: a line that fits, or null. */
    public Line attempt(Target target, Random random) {
        Tense tense = target.tense() != null ? target.tense() : random.nextInt(3) == 0 ? Tense.PAST : Tense.PRESENT;
        // Lines of a few syllables are a word or two.
        Mood mood = target.syllables() > 0 && target.syllables() <= 3 ? Mood.SHORT : target.mood();
        List<Slot> plan = LineGrammar.plan(mood, tense, random);
        List<Word> filled = fill(plan, target, random);
        if (filled == null) return null;

        String text = render(filled);
        PoemAnalysis analysis = PoemAnalyzer.analyze(PoemParser.parse(text), pronouncer);
        if (analysis.lines().isEmpty()) return null;
        PoemAnalysis.LineAnalysis scanned = analysis.lines().get(0);
        int syllables = scanned.syllables();
        if (target.syllables() > 0 && syllables != target.syllables()) return null;
        if (target.syllables() == 0 && (syllables < FREE_MIN_SYLLABLES || syllables > FREE_MAX_SYLLABLES)) return null;
        if (target.meterName() != null
                && (scanned.meter() == null || !target.meterName().equals(scanned.meter().name()))) return null;
        return new Line(text, filled, syllables, scanned.meter());
    }

    // -------------------------------------------------------------------------
    // Filling

    private List<Word> fill(List<Slot> plan, Target target, Random random) {
        int lastOpen = -1, lastWord = -1;
        for (int i = 0; i < plan.size(); i++) {
            if (plan.get(i).isOpen()) lastOpen = i;
            if (!plan.get(i).isPunctuation()) lastWord = i;
        }
        // A rhyme needs the line to end on a word to fill.
        if (target.rhyme() != null && lastOpen != lastWord) return null;

        // Syllables the written words take, after each slot.
        int[] fixedAfter = new int[plan.size() + 1];
        int[] openAfter = new int[plan.size() + 1];
        for (int i = plan.size() - 1; i >= 0; i--) {
            Slot s = plan.get(i);
            fixedAfter[i] = fixedAfter[i + 1] + (s.isOpen() || s.isPunctuation() ? 0 : syllablesOf(s.text()));
            openAfter[i] = openAfter[i + 1] + (s.isOpen() ? 1 : 0);
        }

        List<Word> result = new ArrayList<>();
        Set<String> used = new HashSet<>();
        int position = 0;
        boolean first = true;
        for (int i = 0; i < plan.size(); i++) {
            Slot slot = plan.get(i);
            if (slot.isPunctuation()) {
                result.add(new Word(slot.text(), null));
                continue;
            }
            if (!slot.isOpen()) {
                String text = slot.text();
                if (first && target.firstLetter() != null && Character.toLowerCase(text.charAt(0)) != target.firstLetter()) return null;
                Pronunciation p = pronounce(text);
                int syllables = p == null ? 1 : p.syllables();
                if (target.pattern() != null && syllables > 1 && !fitsMeter(WordFinder.stressShape(p.phonemes()), target.pattern(), position)) return null;
                position += syllables;
                result.add(new Word(text, null));
                first = false;
                continue;
            }

            boolean isFirst = first;
            boolean isRhyme = target.rhyme() != null && i == lastOpen;
            int start = position;
            List<Integer> sizes = sizes(target, position, fixedAfter[i + 1], openAfter[i + 1], random);
            Entry chosen = null;
            for (int size : sizes) {
                Predicate<Entry> fits = e -> (size == 0 || e.syllables() == size)
                        && e.syllables() <= MAX_WORD_SYLLABLES
                        && !used.contains(e.lemma())
                        && (target.pattern() == null || fitsMeter(e.stress(), target.pattern(), start))
                        && (target.startSound() == null || target.startSound().equals(e.startSound()))
                        && (!isFirst || target.firstLetter() == null || e.word().charAt(0) == target.firstLetter())
                        && (!isRhyme || (target.rhyme().equals(e.rhyme()) && !target.avoid().contains(e.word())
                                && !target.avoid().contains(e.lemma())));
                chosen = isRhyme ? drawRhyme(slot.tag(), target.rhyme(), random, fits) : words.draw(slot.tag(), random, fits);
                if (chosen != null) break;
            }
            if (chosen == null) return null;
            used.add(chosen.lemma());
            position += chosen.syllables();
            result.add(new Word(chosen.word(), slot.tag()));
            first = false;
        }
        if (target.syllables() > 0 && position != target.syllables()) return null;
        return result;
    }

    /** A rhyme for the last word: from the words that rhyme, rather than scanning the whole bank. */
    private Entry drawRhyme(String tag, String rhyme, Random random, Predicate<Entry> fits) {
        return words.drawRhyme(rhyme, random, e -> e.tag().equals(tag) && fits.test(e));
    }

    /**
     * The sizes to try for a word, in order: 0 for any size when the line
     * has no length to fit, otherwise what's left to share out, mostly
     * short words.
     */
    private static List<Integer> sizes(Target target, int position, int fixedAfter, int openAfter, Random random) {
        if (target.syllables() == 0) return List.of(0);
        int left = target.syllables() - position - fixedAfter;
        if (openAfter == 0) return left >= 1 && left <= MAX_WORD_SYLLABLES ? List.of(left) : List.of();
        int most = Math.min(MAX_WORD_SYLLABLES, left - openAfter);
        // Short words first, usually: each size is ranked by itself plus a
        // random amount, so a two-syllable word often goes before a one.
        Map<Integer, Double> rank = new HashMap<>();
        for (int s = 1; s <= most; s++) rank.put(s, s + random.nextDouble() * 2);
        List<Integer> sizes = new ArrayList<>(rank.keySet());
        sizes.sort((a, b) -> Double.compare(rank.get(a), rank.get(b)));
        return sizes;
    }

    /**
     * Whether a word's stresses fit the beats where it starts. One syllable
     * fits anywhere; a longer word's stressed syllables must land on beats
     * and its unstressed ones off them. A secondary stress goes either way.
     */
    static boolean fitsMeter(String stress, String pattern, int start) {
        if (start + stress.length() > pattern.length()) return false;
        if (stress.length() == 1) return true;
        for (int k = 0; k < stress.length(); k++) {
            char mark = stress.charAt(k);
            char beat = pattern.charAt(start + k);
            if (mark == '/' && beat != '/') return false;
            if (mark == 'x' && beat == '/') return false;
        }
        return true;
    }

    /** A word's rhyme, for rhyming other lines with it; null if it can't be pronounced. */
    public String rhymeOf(String word) {
        Pronunciation p = pronounce(word);
        return p == null ? null : WordBank.rhyme(p.phonemes());
    }

    private int syllablesOf(String text) {
        Pronunciation p = pronounce(text);
        return p == null ? 1 : p.syllables();
    }

    private Pronunciation pronounce(String text) {
        return written.computeIfAbsent(text.toLowerCase(Locale.ROOT), pronouncer::pronounce);
    }

    // -------------------------------------------------------------------------
    // Writing it out

    /**
     * The words as a line: spaced, punctuation against the word before it,
     * the first word capitalised, "a" made "an" before a vowel sound.
     */
    String render(List<Word> line) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < line.size(); i++) {
            String w = line.get(i).text();
            if (w.equals("a") && i + 1 < line.size() && startsWithVowelSound(line.get(i + 1).text())) w = "an";
            boolean punctuation = !Character.isLetter(w.charAt(0));
            if (!text.isEmpty() && !punctuation) text.append(' ');
            text.append(w);
        }
        return capitalise(text.toString());
    }

    private boolean startsWithVowelSound(String word) {
        Pronunciation p = pronounce(word);
        if (p == null || p.phonemes().isEmpty()) return "aeiou".indexOf(Character.toLowerCase(word.charAt(0))) >= 0;
        return "vowel".equals(WordFinder.startSound(p.phonemes()));
    }

    static String capitalise(String text) {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
}
