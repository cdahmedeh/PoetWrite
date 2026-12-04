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

import rita.RiTa;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * PoetWrite's link to RiTa (https://rednoise.org/rita, GPLv3): tagging for
 * the tagger, and the dictionary and inflections for the generators'
 * word bank ({@link Inflections}). The only class that uses RiTa directly.
 */
final class RitaBackend implements PartOfSpeechTagger.Backend {

    @Override
    public String[] pos(String[] tokens) {
        return RiTa.pos(tokens);
    }

    @Override
    public boolean isNoun(String word) {
        return RiTa.isNoun(word);
    }

    @Override
    public boolean isVerb(String word) {
        return RiTa.isVerb(word);
    }

    @Override
    public boolean isAdjective(String word) {
        return RiTa.isAdjective(word);
    }

    /**
     * Each word of RiTa's dictionary with its parts of speech, most common
     * first: "abandoned" is past tense, past participle, adjective. Its
     * entries are a pronunciation, then the tags separated by spaces.
     */
    static void forEachWord(BiConsumer<String, List<String>> action) {
        for (Map.Entry<String, String[]> entry : RiTa.lexicon().dict.entrySet()) {
            String[] data = entry.getValue();
            if (data != null && data.length > 1 && data[1] != null) {
                action.accept(entry.getKey(), Arrays.asList(data[1].trim().split("\\s+")));
            }
        }
    }

    static String plural(String noun) {
        return RiTa.pluralize(noun);
    }

    static String thirdPerson(String verb) {
        return RiTa.conjugate(verb, RiTa.opts("tense", RiTa.PRESENT, "person", RiTa.THIRD, "number", RiTa.SINGULAR));
    }

    static String past(String verb) {
        return RiTa.conjugate(verb, RiTa.opts("tense", RiTa.PAST, "person", RiTa.THIRD, "number", RiTa.SINGULAR));
    }

    static String gerund(String verb) {
        return RiTa.presentPart(verb);
    }
}
