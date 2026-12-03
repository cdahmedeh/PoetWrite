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

package net.cdahmedeh.poetwrite.grammar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Tags words with their part of speech in context, so "light" is an
 * adjective in "a light rain" and a verb in "light the candle".
 *
 * The tagging itself is RiTa's: a dictionary of each word's possible tags,
 * plus rules for context and for unknown words. A few corrections follow,
 * for mistakes that show up in poems:
 * <ol>
 *   <li>A tag the word can't have: "vies" tagged a plural noun, though
 *       neither it nor "vie" is a noun, becomes a verb; "insipid" tagged a
 *       noun becomes an adjective. Words RiTa doesn't know at all, which it
 *       calls nouns, become adjectives if they end like one: "depletable".</li>
 *   <li>After a modal ("will", "cannot"), optionally with "not", or with
 *       the subject in a question ("can I live"): a verb. "will not fight".</li>
 *   <li>After "to": a verb, if the word can be one. "to dim".</li>
 *   <li>"the dimmest": a superlative adjective, not a noun.</li>
 *   <li>A sentence starting with a verb before "the" or "my": an
 *       imperative. "Light the candle".</li>
 * </ol>
 * Possessives are tagged without their 's ("mind's" as "mind"), then
 * marked: "nn+pos".
 *
 * RiTa is reached through {@link Backend}, so the corrections can be
 * tested without it. {@link #rita()} gives the real one.
 */
public final class PartOfSpeechTagger {

    /** What the tagger needs from RiTa. */
    public interface Backend {
        /** One tag per token, Penn Treebank, any case. */
        String[] pos(String[] tokens);
        boolean isNoun(String word);
        boolean isVerb(String word);
        boolean isAdjective(String word);
    }

    private static final Set<String> SENTENCE_ENDS = Set.of(".", "!", "?", ";", ":");
    private static final Set<String> BETWEEN_MODAL_AND_VERB = Set.of(
            "not", "n't", "never", "ever", "always", "really", "just", "still", "even",
            "i", "you", "he", "she", "it", "we", "they");

    // Endings that mark an unknown word as an adjective.
    private static final List<String> ADJECTIVE_ENDINGS = List.of(
            "able", "ible", "ous", "ful", "less", "ive", "ical", "ish", "esque");

    private final Backend backend;

    public PartOfSpeechTagger(Backend backend) {
        this.backend = backend;
    }

    /** The tagger backed by RiTa. Loads RiTa's dictionary; call off the UI thread. */
    public static PartOfSpeechTagger rita() {
        PartOfSpeechTagger tagger = new PartOfSpeechTagger(new RitaBackend());
        tagger.tag(List.of("warm", "up"));      // RiTa loads its dictionary on first use
        return tagger;
    }

    /**
     * Tags a run of tokens: words and punctuation, in order. Give it whole
     * stanzas, not single words, so it has context.
     *
     * @return one lowercase tag per token
     */
    public List<String> tag(List<String> tokens) {
        int n = tokens.size();
        boolean[] possessive = new boolean[n];
        String[] plain = new String[n];
        for (int i = 0; i < n; i++) {
            String token = tokens.get(i).replace('’', '\'');
            possessive[i] = token.length() > 2 && token.toLowerCase().endsWith("'s");
            plain[i] = possessive[i] ? token.substring(0, token.length() - 2) : token;
        }

        String[] raw = n == 0 ? new String[0] : backend.pos(plain);
        String[] tags = new String[n];
        for (int i = 0; i < n; i++) tags[i] = i < raw.length && raw[i] != null ? raw[i].toLowerCase() : "nn";

        for (int i = 0; i < n; i++) {
            String word = plain[i].toLowerCase();
            String tag = tags[i];

            // 1. A tag the word can't have.
            if ((tag.equals("nn") || tag.equals("nns")) && !isNounOrPlural(word)) {
                String verb = verbStem(word);
                if (verb != null) tags[i] = verb.equals(word) ? "vb" : "vbz";
                else if (backend.isAdjective(word) || looksLikeAdjective(word)) tags[i] = "jj";
            }

            // 2. After a modal, a verb.
            int before = i - 1;
            while (before >= 0 && BETWEEN_MODAL_AND_VERB.contains(plain[before].toLowerCase())) before--;
            if (before >= 0 && before < i && tags[before].equals("md") && !tags[i].startsWith("vb") && backend.isVerb(word)) {
                tags[i] = "vb";
            }

            // 3. After "to", a verb.
            if (i > 0 && tags[i - 1].equals("to") && !tags[i].startsWith("vb") && backend.isVerb(word)) {
                tags[i] = "vb";
            }

            // 4. "the dimmest".
            String adjective = superlativeStem(word);
            if (adjective != null && tags[i].startsWith("nn") && backend.isAdjective(adjective)) {
                tags[i] = "jjs";
            }

            // 5. An imperative.
            boolean sentenceStart = i == 0 || SENTENCE_ENDS.contains(plain[i - 1]);
            if (sentenceStart && tags[i].equals("nn") && i + 1 < n
                    && (tags[i + 1].equals("dt") || tags[i + 1].equals("prp$")) && backend.isVerb(word)) {
                tags[i] = "vb";
            }
        }

        List<String> result = new ArrayList<>(Arrays.asList(tags));
        for (int i = 0; i < n; i++) if (possessive[i]) result.set(i, tags[i] + "+pos");
        return result;
    }

    private static boolean looksLikeAdjective(String word) {
        for (String ending : ADJECTIVE_ENDINGS) {
            if (word.endsWith(ending) && word.length() > ending.length() + 2) return true;
        }
        return false;
    }

    private boolean isNounOrPlural(String word) {
        if (backend.isNoun(word)) return true;
        for (String stem : pluralStems(word)) if (backend.isNoun(stem)) return true;
        return false;
    }

    /** The word, or its base without a third-person -s, if that's a verb; else null. */
    private String verbStem(String word) {
        if (backend.isVerb(word)) return word;
        for (String stem : pluralStems(word)) if (backend.isVerb(stem)) return stem;
        return null;
    }

    private static List<String> pluralStems(String word) {
        List<String> stems = new ArrayList<>();
        if (word.endsWith("ies") && word.length() > 4) stems.add(word.substring(0, word.length() - 3) + "y");
        if (word.endsWith("es") && word.length() > 3) stems.add(word.substring(0, word.length() - 2));
        if (word.endsWith("s") && word.length() > 2) stems.add(word.substring(0, word.length() - 1));
        return stems;
    }

    /** "dimmest" -> "dim", "darkest" -> "dark"; null if not -est. */
    private static String superlativeStem(String word) {
        if (!word.endsWith("est") || word.length() < 6) return null;
        String stem = word.substring(0, word.length() - 3);
        int last = stem.length() - 1;
        if (stem.charAt(last) == stem.charAt(last - 1)) stem = stem.substring(0, last);
        return stem;
    }
}
