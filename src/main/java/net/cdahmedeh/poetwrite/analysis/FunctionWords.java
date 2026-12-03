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

package net.cdahmedeh.poetwrite.analysis;

import java.util.Set;

/**
 * Small grammatical words: articles, pronouns, prepositions, conjunctions,
 * helping verbs. In speech they're usually unstressed ("the CI-ty SLEEPS"),
 * so meter treats them as weak, and sound devices ignore them: "the" and
 * "this" don't make an alliteration.
 */
public final class FunctionWords {
    private FunctionWords() {}

    private static final Set<String> WORDS = Set.of(
            // articles and determiners
            "a", "an", "the", "this", "that", "these", "those", "some", "any", "each", "every", "no",
            // pronouns and possessives
            "i", "me", "my", "mine", "you", "your", "yours", "he", "him", "his", "she", "her", "hers",
            "it", "its", "we", "us", "our", "ours", "they", "them", "their", "theirs", "thee", "thou",
            "thy", "thine", "ye", "who", "whom", "whose", "which", "what",
            // prepositions
            "at", "by", "for", "from", "in", "into", "of", "off", "on", "onto", "to", "with", "as",
            "upon", "o'er", "till", "than", "through", "thru",
            // conjunctions
            "and", "but", "or", "nor", "so", "yet", "if", "when", "while", "though", "because", "since",
            // helping verbs
            "am", "is", "are", "was", "were", "be", "been", "being", "do", "does", "did", "has", "have",
            "had", "will", "would", "shall", "should", "can", "could", "may", "might", "must",
            // contractions
            "i'm", "i'll", "i've", "i'd", "it's", "you're", "we're", "they're", "he's", "she's",
            "that's", "there's", "'tis", "'twas");

    /** Whether a word, in any case, is a small grammatical one. */
    public static boolean contains(String word) {
        return WORDS.contains(word.toLowerCase().replace('’', '\''));
    }
}
