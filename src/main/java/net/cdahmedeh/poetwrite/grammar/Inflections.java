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

import java.util.List;
import java.util.function.BiConsumer;

/**
 * RiTa's dictionary and word forms, for the generators: which parts of
 * speech each word can be, and plurals and verb forms ("leaf" to "leaves",
 * "sing" to "sang"). The first call loads RiTa's dictionary; call off the
 * UI thread.
 */
public final class Inflections {
    private Inflections() {}

    /** Each word of RiTa's dictionary with its Penn Treebank tags, most common first. */
    public static void forEachDictionaryWord(BiConsumer<String, List<String>> action) {
        RitaBackend.forEachWord(action);
    }

    /** "leaves" for "leaf"; the same word for a noun with no plural ("grief"). */
    public static String plural(String noun) {
        return RitaBackend.plural(noun);
    }

    /** "sings" for "sing". */
    public static String thirdPerson(String verb) {
        return RitaBackend.thirdPerson(verb);
    }

    /** "sang" for "sing". */
    public static String past(String verb) {
        return RitaBackend.past(verb);
    }

    /** "singing" for "sing". */
    public static String gerund(String verb) {
        return RitaBackend.gerund(verb);
    }
}
