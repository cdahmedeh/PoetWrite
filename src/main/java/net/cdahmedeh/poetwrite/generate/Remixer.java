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

import net.cdahmedeh.poetwrite.analysis.FunctionWords;
import net.cdahmedeh.poetwrite.generate.WordBank.Entry;
import net.cdahmedeh.poetwrite.pronunciation.Pronouncer;
import net.cdahmedeh.poetwrite.pronunciation.Pronunciation;
import net.cdahmedeh.poetwrite.search.WordFinder;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Changes up a line: swaps some of its words for others of the same part
 * of speech and form ("the river burns" → "the orchard burns"), keeping
 * the rest of the line, its punctuation and capitals as they were. The
 * last word stays, so the line still rhymes where it did, except when
 * keeping the rhythm, where it's swapped for an exact rhyme.
 */
public final class Remixer {
    private Remixer() {}

    /** What to swap. */
    public enum Change {
        NOUNS("nouns", "swap the nouns"),
        VERBS("verbs", "swap the verbs"),
        DESCRIBING("adjectives and adverbs", "swap the describing words"),
        EVERYTHING("every word", "swap every noun, verb, adjective and adverb"),
        SAME_RHYTHM("keeping the rhythm", "swap every word for one with the same stresses, and the last for a rhyme: the meter and rhyme stay");

        public final String label;
        public final String description;

        Change(String label, String description) {
            this.label = label;
            this.description = description;
        }
    }

    /**
     * A word of the line: where it is, and its part of speech (lowercase
     * Penn Treebank, from the poem's analysis).
     */
    public record Token(String text, int start, int end, String tag) {}

    /** A changed line, and which words changed to what, in order. */
    public record Remix(String text, List<String> from, List<String> to) {}

    private static final Set<String> NOUNS = Set.of("nn", "nns");
    private static final Set<String> VERBS = Set.of("vb", "vbp", "vbz", "vbd", "vbn", "vbg");
    private static final Set<String> DESCRIBING = Set.of("jj", "rb");
    // Adverbs that do grammar's work rather than describe.
    private static final Set<String> KEEP = Set.of("not", "never", "so", "very", "too", "just", "only", "also",
            "then", "there", "here", "now", "n't", "even", "ever", "again", "still");
    private static final int ATTEMPTS_PER_RESULT = 8;

    /** Up to {@code count} different remixes of a line. */
    public static List<Remix> remix(String line, List<Token> tokens, Change change, Vocabulary words,
                                    Pronouncer pronouncer, Random random, int count) {
        Map<String, Remix> results = new LinkedHashMap<>();
        for (int i = 0; i < count * ATTEMPTS_PER_RESULT && results.size() < count; i++) {
            Remix remix = attempt(line, tokens, change, words, pronouncer, random);
            if (remix != null && !remix.text().equals(line)) results.putIfAbsent(remix.text().toLowerCase(Locale.ROOT), remix);
        }
        return new ArrayList<>(results.values());
    }

    /** Whether a line has any word this change would swap. */
    public static boolean canChange(List<Token> tokens, Change change) {
        for (int i = 0; i < tokens.size(); i++) {
            if (swappable(tokens.get(i), change) && (i < tokens.size() - 1 || change == Change.SAME_RHYTHM)) return true;
        }
        return false;
    }

    private static Remix attempt(String line, List<Token> tokens, Change change, Vocabulary words,
                                 Pronouncer pronouncer, Random random) {
        StringBuilder text = new StringBuilder();
        List<String> from = new ArrayList<>(), to = new ArrayList<>();
        Set<String> used = new HashSet<>();
        int at = 0;
        boolean everything = change == Change.EVERYTHING || change == Change.SAME_RHYTHM;
        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            boolean last = i == tokens.size() - 1;
            if (!swappable(token, change) || (last && change != Change.SAME_RHYTHM)) continue;
            // Swap all of them, or for a mixed change most of them.
            if (!everything && random.nextInt(100) < 15) continue;

            String tag = token.tag().equals("vbp") ? "vb" : token.tag();
            Pronunciation sound = pronouncer.pronounce(token.text());
            String stress = sound == null ? null : WordFinder.stressShape(sound.phonemes());
            String rhyme = sound == null ? null : WordBank.rhyme(sound.phonemes());
            String lower = token.text().toLowerCase(Locale.ROOT);
            Entry swap;
            if (change == Change.SAME_RHYTHM) {
                if (stress == null) continue;
                if (last) {
                    swap = words.drawRhyme(rhyme, random, e -> e.tag().equals(tag) && e.stress().equals(stress)
                            && !e.word().equals(lower) && !used.contains(e.lemma()));
                } else {
                    swap = words.draw(tag, random, e -> e.stress().equals(stress) && !e.word().equals(lower)
                            && !used.contains(e.lemma()));
                }
            } else {
                swap = words.draw(tag, random, e -> !e.word().equals(lower) && !used.contains(e.lemma()));
            }
            if (swap == null) continue;
            used.add(swap.lemma());

            String replacement = matchCase(swap.word(), token.text());
            text.append(line, at, token.start());
            fixArticle(text, replacement, pronouncer);
            text.append(replacement);
            at = token.end();
            from.add(token.text());
            to.add(replacement);
        }
        if (from.isEmpty()) return null;
        text.append(line.substring(at));
        return new Remix(text.toString(), from, to);
    }

    private static boolean swappable(Token token, Change change) {
        String tag = token.tag();
        if (tag == null || FunctionWords.contains(token.text()) || KEEP.contains(token.text().toLowerCase(Locale.ROOT))) return false;
        if (!token.text().chars().allMatch(Character::isLetter)) return false;
        return switch (change) {
            case NOUNS -> NOUNS.contains(tag);
            case VERBS -> VERBS.contains(tag);
            case DESCRIBING -> DESCRIBING.contains(tag);
            case EVERYTHING, SAME_RHYTHM -> NOUNS.contains(tag) || VERBS.contains(tag) || DESCRIBING.contains(tag);
        };
    }

    /** Before a new word, "a" becomes "an" if it now starts with a vowel sound, and back. */
    private static void fixArticle(StringBuilder text, String next, Pronouncer pronouncer) {
        int end = text.length();
        while (end > 0 && text.charAt(end - 1) == ' ') end--;
        int start = end;
        while (start > 0 && Character.isLetter(text.charAt(start - 1))) start--;
        String article = text.substring(start, end);
        if (!article.equalsIgnoreCase("a") && !article.equalsIgnoreCase("an")) return;
        Pronunciation p = pronouncer.pronounce(next);
        boolean vowel = p != null && !p.phonemes().isEmpty() && "vowel".equals(WordFinder.startSound(p.phonemes()));
        String fixed = vowel ? "an" : "a";
        if (Character.isUpperCase(article.charAt(0))) fixed = Character.toUpperCase(fixed.charAt(0)) + fixed.substring(1);
        text.replace(start, end, fixed);
    }

    private static String matchCase(String word, String like) {
        if (like.length() > 1 && like.equals(like.toUpperCase(Locale.ROOT))) return word.toUpperCase(Locale.ROOT);
        if (Character.isUpperCase(like.charAt(0))) return Character.toUpperCase(word.charAt(0)) + word.substring(1);
        return word;
    }
}
