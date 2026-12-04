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

package net.cdahmedeh.poetwrite.spelling;

import net.cdahmedeh.poetwrite.lexicon.Lexicon;
import net.cdahmedeh.poetwrite.pronunciation.Pronouncer;
import net.cdahmedeh.poetwrite.pronunciation.Pronunciation;
import net.cdahmedeh.poetwrite.pronunciation.Pronunciation.Source;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/**
 * Whether a word is spelled right, and what it might have meant.
 *
 * <b>The words:</b> SCOWL's lists up to size 70, in every spelling (American,
 * British, Canadian, Australian), plus {@code spelling/extra.txt}: the
 * contractions and poetic forms no rule gives ("o'er", "'tis", "won't").
 * Forms with apostrophes are worked out from the word they're built on:
 * <ul>
 *   <li>possessives: "mind's", "stars'"</li>
 *   <li>contractions: "don't", "she'll", "we're", "could've"</li>
 *   <li>poetic elisions: "lov'd" and "whisper'd" for -ed, "know'st",
 *       "runnin'" for -ing</li>
 *   <li>quoted words: 'hello'</li>
 * </ul>
 * Hyphenated words are right when each part is. Words with digits, and
 * single letters, are always right.
 *
 * <b>In a poem</b> ({@link #isCorrectInPoem}), a capitalised word the
 * pronunciation dictionary knows counts as a name ("Juliet", "Toronto"). At
 * the start of a line, where every word is capitalised, it also has to be
 * fairly common, so "Thier" and "Nite" (both in the pronunciation
 * dictionary) are still caught there.
 *
 * <b>Suggestions</b> ({@link #suggest}): words a couple of typing slips
 * away, words that sound the same (by the spelling's predicted
 * pronunciation: "nite" gives night, "fone" phone), and two words run
 * together ("alot"). Ranked by how small the slip is, whether it sounds the
 * same, and how common the word is. A slip counts less when it's a common
 * one: swapped letters, a vowel for a vowel, a neighbouring key, a doubled
 * or undoubled letter.
 *
 * Immutable once loaded, so safe to share; {@link #load} takes a moment.
 */
public final class SpellChecker {

    private static final String WORDS = "/spelling/words.txt.gz";
    private static final String EXTRA = "/spelling/extra.txt";

    // Capitalised words at the start of a line count as names only this
    // common (Zipf): "Sarah" and "Juliet" are, "Thier" and "Raine" aren't.
    private static final double LINE_START_NAME_ZIPF = 3.2;

    // The largest slip, by weighted cost, a suggestion may be: short words
    // have fewer letters to get wrong, so less room.
    private static final double MAX_COST_SHORT = 1.0;   // up to 4 letters
    private static final double MAX_COST = 2.0;
    private static final double MAX_COST_LONG = 2.5;    // 9 letters or more

    // Ranking: a lower score is better.
    private static final double SOUNDS_SAME_BONUS = 0.9;
    private static final double SOUNDS_CLOSE_BONUS = 0.35;
    private static final double FREQUENCY_WEIGHT = 0.15;
    // Each part of two words run together has to be this common ("a lot").
    private static final double SPLIT_ZIPF = 4.0;
    private static final double SPLIT_COST = 0.8;

    // The cost of each kind of slip.
    private static final double TRANSPOSE = 0.6;
    private static final double VOWEL_FOR_VOWEL = 0.6;
    private static final double NEIGHBOUR_KEY = 0.8;
    private static final double DOUBLED = 0.5;
    private static final double APOSTROPHE = 0.4;
    private static final double VOWEL_LEFT_OUT = 0.8;
    // Changing the first letter is a rarer slip: people know how a word starts.
    private static final double FIRST_LETTER = 0.5;
    // A word that sounds the same counts as at most this far away, however
    // differently it's spelled: "nite" from "night".
    private static final double SOUNDS_SAME_COST = 1.2;
    // Contractions suggested for a missing apostrophe have to be this common.
    private static final double APOSTROPHE_ZIPF = 3.0;

    // Endings with an apostrophe that attach to a word: "she'll", "we're".
    private static final List<String> CLITICS = List.of("'s", "'ll", "'re", "'ve", "'d", "'m", "n't", "'st");

    private static final String[] KEYBOARD = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};
    private static final Map<Character, String> NEIGHBOURS = neighbours();

    /** A suggested spelling. */
    public record Correction(String word, double cost, boolean soundsSame) {}

    private final Set<String> words;
    // For suggestions: the plain lowercase words, grouped by length.
    private final char[][][] byLength;

    private SpellChecker(Set<String> words) {
        this.words = words;
        Map<Integer, List<char[]>> grouped = new HashMap<>();
        int longest = 0;
        for (String word : words) {
            if (word.indexOf('\'') >= 0 || !word.equals(word.toLowerCase(Locale.ROOT))) continue;
            grouped.computeIfAbsent(word.length(), n -> new ArrayList<>()).add(word.toCharArray());
            longest = Math.max(longest, word.length());
        }
        byLength = new char[longest + 1][][];
        for (int n = 0; n <= longest; n++) {
            byLength[n] = grouped.getOrDefault(n, List.of()).toArray(char[][]::new);
        }
    }

    /** Reads the word lists. Takes a moment; call off the UI thread. */
    public static SpellChecker load() throws IOException {
        Set<String> words = new HashSet<>(160_000);
        try (BufferedReader reader = open(WORDS, true)) {
            readInto(reader, words);
        }
        try (BufferedReader reader = open(EXTRA, false)) {
            readInto(reader, words);
        }
        return new SpellChecker(words);
    }

    /** A checker knowing just these words, for tests. */
    public static SpellChecker of(Collection<String> words) {
        return new SpellChecker(new HashSet<>(words));
    }

    // -------------------------------------------------------------------------
    // Checking

    /**
     * Whether a word of a poem is spelled right, allowing for names: see the
     * class comment.
     *
     * @param startsLine whether it's the first word of its line
     * @param pronouncer for names; may be null
     * @param lexicon    for how common a name at the start of a line is; may be null
     */
    public boolean isCorrectInPoem(String word, boolean startsLine, Pronouncer pronouncer, Lexicon lexicon) {
        if (isCorrect(word)) return true;
        if (pronouncer == null || !isCapitalised(word)) return false;
        Pronunciation pronunciation = pronouncer.pronounce(word);
        if (pronunciation == null || pronunciation.source() != Source.DICTIONARY) return false;
        return !startsLine || (lexicon != null && lexicon.frequency(word) >= LINE_START_NAME_ZIPF);
    }

    /** Whether a word is spelled right, on its own: see the class comment. */
    public boolean isCorrect(String word) {
        String w = word.replace('’', '\'').replace('‘', '\'').replace('‐', '-').replace('‑', '-');
        if (w.chars().noneMatch(Character::isLetter) || w.chars().anyMatch(Character::isDigit)) return true;
        if (w.indexOf('-') >= 0) {
            for (String part : w.split("-")) {
                if (!part.isEmpty() && !isCorrect(part)) return false;
            }
            return true;
        }
        if (knowsForm(w)) return true;
        // A quoted word: 'hello'. Only when stripping helps, so "'tis" stays itself.
        String unquoted = stripApostrophes(w);
        return !unquoted.equals(w) && knowsForm(unquoted);
    }

    private boolean knowsForm(String w) {
        if (letters(w) <= 1) return true;
        if (words.contains(w)) return true;
        String lower = w.toLowerCase(Locale.ROOT);
        if (words.contains(lower)) return true;
        // Possessive plurals: "stars'".
        if (lower.endsWith("s'") && words.contains(lower.substring(0, lower.length() - 1))) return true;
        for (String clitic : CLITICS) {
            if (lower.endsWith(clitic) && lower.length() > clitic.length()) {
                String stem = lower.substring(0, lower.length() - clitic.length());
                if (words.contains(stem)) return true;
                // Elided -ed: "lov'd", "whisper'd".
                if (clitic.equals("'d") && (words.contains(stem + "ed") || words.contains(stem + "d"))) return true;
            }
        }
        // Dropped g: "runnin'".
        if (lower.endsWith("in'") && words.contains(lower.substring(0, lower.length() - 1) + "g")) return true;
        return false;
    }

    // -------------------------------------------------------------------------
    // Suggesting

    /**
     * What a misspelled word might have meant, best first, in its case:
     * "Wierd" gives "Weird". Keeps a possessive or contraction: "freind's"
     * gives "friend's". Takes a few tens of milliseconds; call off the UI
     * thread.
     *
     * @param lexicon    for how common words are; may be null
     * @param pronouncer for words that sound the same; may be null
     */
    public List<Correction> suggest(String word, int limit, Lexicon lexicon, Pronouncer pronouncer) {
        String w = stripApostrophes(word.replace('’', '\''));
        String lower = w.toLowerCase(Locale.ROOT);

        // A misspelled word with a correct ending: suggest for the word, keep the ending.
        String suffix = "";
        for (String clitic : CLITICS) {
            if (lower.endsWith(clitic) && lower.length() > clitic.length() + 1) {
                suffix = clitic;
                lower = lower.substring(0, lower.length() - clitic.length());
                break;
            }
        }
        if (lower.isEmpty() || lower.chars().anyMatch(c -> !Character.isLetter(c))) return List.of();

        Map<String, Double> costs = new LinkedHashMap<>();
        Set<String> soundsSame = new HashSet<>();

        // Typing slips.
        double max = lower.length() <= 4 ? MAX_COST_SHORT : lower.length() >= 9 ? MAX_COST_LONG : MAX_COST;
        char[] typed = lower.toCharArray();
        int maxDiff = (int) Math.floor(max / DOUBLED);
        for (int n = Math.max(1, typed.length - maxDiff); n <= Math.min(byLength.length - 1, typed.length + maxDiff); n++) {
            for (char[] candidate : byLength[n]) {
                double cost = cost(typed, candidate, max);
                if (cost <= max) costs.put(new String(candidate), cost);
            }
        }

        // A missing apostrophe: "dont", "youre", "im".
        for (int i = 1; i < lower.length(); i++) {
            String withApostrophe = lower.substring(0, i) + "'" + lower.substring(i);
            if (knowsForm(withApostrophe) && !withApostrophe.endsWith("'d")
                    && (lexicon == null || lexicon.frequency(withApostrophe) >= APOSTROPHE_ZIPF)) {
                costs.put(withApostrophe, APOSTROPHE);
            }
        }

        // Words that sound the same as the spelling would be said.
        List<String> sound = null;
        if (pronouncer != null) {
            Pronunciation guess = pronouncer.pronounce(lower);
            if (guess != null) {
                sound = unstressed(guess.phonemes());
                for (String homophone : pronouncer.homophones(lower)) {
                    if (homophone.indexOf('\'') >= 0 || !words.contains(homophone)) continue;
                    soundsSame.add(homophone);
                    costs.put(homophone, Math.min(SOUNDS_SAME_COST,
                            costs.getOrDefault(homophone, cost(typed, homophone.toCharArray(), Double.MAX_VALUE))));
                }
            }
        }

        List<Correction> corrections = new ArrayList<>();
        Map<String, Double> scores = new HashMap<>();
        for (Map.Entry<String, Double> entry : costs.entrySet()) {
            String candidate = entry.getKey();
            boolean same = soundsSame.contains(candidate);
            double score = entry.getValue();
            if (sound != null && !same && pronouncer != null) {
                Pronunciation p = pronouncer.pronounce(candidate);
                List<String> other = p == null ? null : unstressed(p.phonemes());
                if (sound.equals(other)) same = true;
                else if (other != null && phonemeDistance(sound, other) == 1) score -= SOUNDS_CLOSE_BONUS;
            }
            if (same) score -= SOUNDS_SAME_BONUS;
            if (lexicon != null) score -= FREQUENCY_WEIGHT * lexicon.frequency(candidate);
            scores.put(candidate, score);
            corrections.add(new Correction(candidate, entry.getValue(), same));
        }

        // Two words run together: "alot", "eachother".
        if (lexicon != null) {
            for (int i = 1; i < lower.length(); i++) {
                String a = lower.substring(0, i), b = lower.substring(i);
                if (isSplitPart(a) && isSplitPart(b) && words.contains(a) && words.contains(b)
                        && lexicon.frequency(a) >= SPLIT_ZIPF && lexicon.frequency(b) >= SPLIT_ZIPF) {
                    String both = a + " " + b;
                    boolean same = sound != null && sound.equals(soundOf(a, b, pronouncer));
                    double cost = same ? SPLIT_COST - SOUNDS_SAME_BONUS : SPLIT_COST;
                    scores.put(both, cost - FREQUENCY_WEIGHT * Math.min(lexicon.frequency(a), lexicon.frequency(b)));
                    corrections.add(new Correction(both, SPLIT_COST, same));
                }
            }
        }

        corrections.sort(Comparator.comparingDouble((Correction c) -> scores.get(c.word()))
                .thenComparing(Correction::word));
        List<Correction> result = new ArrayList<>();
        for (Correction c : corrections) {
            if (result.size() >= limit) break;
            result.add(new Correction(matchCase(c.word() + suffix, w), c.cost(), c.soundsSame()));
        }
        return result;
    }

    /**
     * The weighted Damerau-Levenshtein distance (optimal string alignment)
     * from what was typed to a word, or more than {@code max} as soon as
     * it's sure to be.
     */
    static double cost(char[] typed, char[] word, double max) {
        int n = typed.length, m = word.length;
        double[][] d = new double[n + 1][m + 1];
        for (int i = 1; i <= n; i++) d[i][0] = d[i - 1][0] + deletion(typed, i - 1);
        for (int j = 1; j <= m; j++) d[0][j] = d[0][j - 1] + deletion(word, j - 1);
        for (int i = 1; i <= n; i++) {
            double rowMin = Double.MAX_VALUE;
            for (int j = 1; j <= m; j++) {
                double best = d[i - 1][j - 1] + substitution(typed[i - 1], word[j - 1])
                        + (i == 1 && j == 1 && typed[0] != word[0] ? FIRST_LETTER : 0);
                best = Math.min(best, d[i - 1][j] + deletion(typed, i - 1));
                best = Math.min(best, d[i][j - 1] + deletion(word, j - 1));
                if (i > 1 && j > 1 && typed[i - 1] == word[j - 2] && typed[i - 2] == word[j - 1]) {
                    best = Math.min(best, d[i - 2][j - 2] + TRANSPOSE);
                }
                d[i][j] = best;
                rowMin = Math.min(rowMin, best);
            }
            if (rowMin > max) return Double.MAX_VALUE;
        }
        return d[n][m];
    }

    /**
     * Leaving out or adding a letter: cheap when it doubles the one before,
     * cheaper for a vowel ("beatiful").
     */
    private static double deletion(char[] s, int i) {
        if (i > 0 && s[i] == s[i - 1]) return DOUBLED;
        return isVowel(s[i]) ? VOWEL_LEFT_OUT : 1;
    }

    private static double substitution(char a, char b) {
        if (a == b) return 0;
        if (isVowel(a) && isVowel(b)) return VOWEL_FOR_VOWEL;
        String near = NEIGHBOURS.get(a);
        if (near != null && near.indexOf(b) >= 0) return NEIGHBOUR_KEY;
        return 1;
    }

    private static boolean isVowel(char c) {
        return "aeiouy".indexOf(c) >= 0;
    }

    /** Keys next to each key on a QWERTY keyboard, in the row and the rows above and below. */
    private static Map<Character, String> neighbours() {
        Map<Character, String> map = new HashMap<>();
        for (int row = 0; row < KEYBOARD.length; row++) {
            for (int col = 0; col < KEYBOARD[row].length(); col++) {
                StringBuilder near = new StringBuilder();
                for (int r = Math.max(0, row - 1); r <= Math.min(KEYBOARD.length - 1, row + 1); r++) {
                    for (int c = col - 1; c <= col + 1; c++) {
                        if (c >= 0 && c < KEYBOARD[r].length() && !(r == row && c == col)) near.append(KEYBOARD[r].charAt(c));
                    }
                }
                map.put(KEYBOARD[row].charAt(col), near.toString());
            }
        }
        return map;
    }

    /** Each half of two words run together: two letters or more, or "a" or "i". */
    private static boolean isSplitPart(String part) {
        return part.length() >= 2 || part.equals("a") || part.equals("i");
    }

    private static List<String> soundOf(String a, String b, Pronouncer pronouncer) {
        if (pronouncer == null) return null;
        Pronunciation first = pronouncer.pronounce(a), second = pronouncer.pronounce(b);
        if (first == null || second == null) return null;
        List<String> both = new ArrayList<>(unstressed(first.phonemes()));
        both.addAll(unstressed(second.phonemes()));
        return both;
    }

    private static List<String> unstressed(List<String> phonemes) {
        return phonemes.stream().map(p -> p.replaceAll("\\d", "")).toList();
    }

    private static int phonemeDistance(List<String> a, List<String> b) {
        int[] previous = new int[b.size() + 1], current = new int[b.size() + 1];
        for (int j = 0; j <= b.size(); j++) previous[j] = j;
        for (int i = 1; i <= a.size(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.size(); j++) {
                current[j] = Math.min(Math.min(current[j - 1], previous[j]) + 1,
                        previous[j - 1] + (a.get(i - 1).equals(b.get(j - 1)) ? 0 : 1));
            }
            int[] t = previous; previous = current; current = t;
        }
        return previous[b.size()];
    }

    // -------------------------------------------------------------------------
    // Helpers

    /** "Weird" for "Wierd", "WEIRD" for "WIERD". */
    private static String matchCase(String suggestion, String typed) {
        // "I" and its contractions are always capitalised: "im" gives "I'm".
        if (suggestion.equals("i") || suggestion.startsWith("i'")) suggestion = "I" + suggestion.substring(1);
        if (typed.length() > 1 && typed.equals(typed.toUpperCase(Locale.ROOT)) && !typed.equals(typed.toLowerCase(Locale.ROOT))) {
            return suggestion.toUpperCase(Locale.ROOT);
        }
        if (!typed.isEmpty() && Character.isUpperCase(typed.charAt(0))) {
            return Character.toUpperCase(suggestion.charAt(0)) + suggestion.substring(1);
        }
        return suggestion;
    }

    private static boolean isCapitalised(String word) {
        return !word.isEmpty() && Character.isUpperCase(word.charAt(0));
    }

    private static String stripApostrophes(String w) {
        int start = 0, end = w.length();
        while (start < end && w.charAt(start) == '\'') start++;
        while (end > start && w.charAt(end - 1) == '\'') end--;
        return w.substring(start, end);
    }

    private static int letters(String w) {
        return (int) w.chars().filter(Character::isLetter).count();
    }

    private static void readInto(BufferedReader reader, Set<String> words) throws IOException {
        String line;
        while ((line = reader.readLine()) != null) {
            line = line.strip();
            if (!line.isEmpty() && !line.startsWith("#")) words.add(line);
        }
    }

    private static BufferedReader open(String resource, boolean gzipped) throws IOException {
        InputStream stream = SpellChecker.class.getResourceAsStream(resource);
        if (stream == null) throw new IOException("Missing resource " + resource);
        return new BufferedReader(new InputStreamReader(gzipped ? new GZIPInputStream(stream) : stream, StandardCharsets.UTF_8));
    }
}
