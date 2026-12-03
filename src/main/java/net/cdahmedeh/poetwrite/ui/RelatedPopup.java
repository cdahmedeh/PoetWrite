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

package net.cdahmedeh.poetwrite.ui;

import net.cdahmedeh.poetwrite.lexicon.Lexicon.Link;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A word's related words, as a group of popup rows, in the word hover and
 * in the wizard's previews:
 * <pre>
 *   Similar      dim, gloomy, dusky, darkening
 *   Opposite     light
 *   Associated   darkness, shadow, lightness
 * </pre>
 * Similar words first, then contrast, then the word's place among others.
 * A word shows once, under the first link listing it ("light" is an
 * opposite of "dark", not also associated). Links without words are left
 * out, and so is the group, with nothing to show.
 */
final class RelatedPopup {
    private RelatedPopup() {}

    private static final List<Link> ORDER = List.of(
            Link.SAME_MEANING, Link.OPPOSITE, Link.BROADER, Link.NARROWER, Link.PARTS, Link.WHOLES, Link.ASSOCIATED);

    /** Adds the group, after a gap, if there's anything in it. */
    static Popups addRows(Popups popup, Map<Link, List<String>> related) {
        Set<String> shown = new HashSet<>();
        boolean first = true;
        for (Link link : ORDER) {
            List<String> words = related.getOrDefault(link, List.of()).stream().filter(shown::add).toList();
            if (words.isEmpty()) continue;
            if (first) popup.section();
            first = false;
            popup.wrapped(label(link), Popups.escape(String.join(", ", words)));
        }
        return popup;
    }

    private static String label(Link link) {
        return switch (link) {
            case SAME_MEANING -> Strings.HOVER_SIMILAR;
            case OPPOSITE -> Strings.HOVER_OPPOSITE;
            case BROADER -> Strings.HOVER_KIND_OF;
            case NARROWER -> Strings.HOVER_KINDS;
            case PARTS -> Strings.HOVER_PARTS;
            case WHOLES -> Strings.HOVER_PART_OF;
            case ASSOCIATED -> Strings.HOVER_ASSOCIATED;
        };
    }
}
