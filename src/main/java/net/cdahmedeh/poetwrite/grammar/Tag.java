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

import java.util.Map;
import java.util.Set;

/**
 * A part-of-speech tag and how to say it plainly. Tags are the Penn
 * Treebank set RiTa uses, lowercase: "nn" is a noun, "vbd" a verb in the
 * past tense.
 */
public final class Tag {
    private Tag() {}

    /** The broad classes, as the dictionary (WordNet) groups meanings. */
    public enum Category { NOUN, VERB, ADJECTIVE, ADVERB, OTHER }

    private static final Map<String, String> LABELS = Map.ofEntries(
            Map.entry("nn", "noun"), Map.entry("nns", "noun, plural"),
            Map.entry("nnp", "proper noun"), Map.entry("nnps", "proper noun, plural"),
            Map.entry("vb", "verb"), Map.entry("vbd", "verb, past tense"),
            Map.entry("vbg", "verb, -ing form"), Map.entry("vbn", "verb, past participle"),
            Map.entry("vbp", "verb, present tense"), Map.entry("vbz", "verb, present tense"),
            Map.entry("md", "modal verb"),
            Map.entry("jj", "adjective"), Map.entry("jjr", "adjective, comparative"),
            Map.entry("jjs", "adjective, superlative"),
            Map.entry("rb", "adverb"), Map.entry("rbr", "adverb, comparative"),
            Map.entry("rbs", "adverb, superlative"), Map.entry("wrb", "adverb"),
            Map.entry("prp", "pronoun"), Map.entry("prp$", "possessive pronoun"),
            Map.entry("wp", "pronoun"), Map.entry("wp$", "possessive pronoun"),
            Map.entry("dt", "determiner"), Map.entry("pdt", "determiner"), Map.entry("wdt", "determiner"),
            Map.entry("cc", "conjunction"), Map.entry("cd", "number"), Map.entry("uh", "interjection"),
            Map.entry("ex", "existential “there”"), Map.entry("rp", "particle"),
            Map.entry("fw", "foreign word"), Map.entry("sym", "symbol"), Map.entry("ls", "list marker"));

    // Penn's IN covers prepositions and subordinating conjunctions alike.
    private static final Set<String> SUBORDINATORS = Set.of(
            "while", "because", "although", "though", "if", "unless", "since", "whether",
            "whereas", "than", "that", "till", "until", "once", "lest");

    /**
     * A tag in plain words. Some tags need the word or the next tag to say
     * which they are: "in" is "preposition" or "conjunction", "to" is
     * "preposition" or "infinitive marker" (before a verb).
     *
     * @return the label, or null for punctuation and unknown tags
     */
    public static String label(String tag, String word, String nextTag) {
        if (tag == null) return null;
        String base = tag.replace("+pos", "");
        String label = switch (base) {
            case "in" -> SUBORDINATORS.contains(word.toLowerCase()) ? "conjunction" : "preposition";
            case "to" -> nextTag != null && nextTag.startsWith("vb") ? "infinitive marker" : "preposition";
            default -> LABELS.get(base);
        };
        if (label != null && tag.endsWith("+pos")) label += ", possessive";
        return label;
    }

    public static Category category(String tag) {
        if (tag == null) return Category.OTHER;
        if (tag.startsWith("nn")) return Category.NOUN;
        if (tag.startsWith("vb")) return Category.VERB;
        if (tag.startsWith("jj")) return Category.ADJECTIVE;
        if (tag.startsWith("rb")) return Category.ADVERB;
        return Category.OTHER;
    }
}
