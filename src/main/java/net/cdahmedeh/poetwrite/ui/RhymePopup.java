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

import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.LineAnalysis;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.LineRhyme;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.Partner;
import net.cdahmedeh.poetwrite.analysis.RhymeMatcher;

/**
 * How a line rhymes, as popup rows. Shown when hovering a row's rhyme
 * letter in the gutter, and when hovering the underlined letters in the
 * text:
 * <pre>
 *   Rhyming Pattern   A=
 *   Ends In           -ness
 *   Rhyme             Slant rhyme: same unstressed ending
 *   Rhymes With       soulless (line 1), vastness (line 3)
 * </pre>
 * The pattern and the ending come first: they're what the gutter and the
 * underline show.
 * Also the marks after a rhyme letter, which the gutter draws too.
 */
final class RhymePopup {
    private RhymePopup() {}

    static final String SLANT_MARK = "~";
    static final String SAME_ENDING_MARK = "=";

    // The popup lists at most this many other lines of the group.
    private static final int MAX_PARTNERS = 6;

    /** What follows a line's rhyme letter: nothing for an exact rhyme, "~" or "=" for slant. */
    static String mark(LineAnalysis info) {
        if (!info.slant()) return "";
        return info.rhyme().kind() == RhymeMatcher.Kind.ENDING ? SAME_ENDING_MARK : SLANT_MARK;
    }

    /** Adds the rows for a line, or "No rhyme" if it has none. */
    static Popups addRows(Popups popup, LineAnalysis info) {
        LineRhyme rhyme = info.rhyme();
        if (rhyme == null) {
            return popup.row(Strings.HOVER_RHYMING_PATTERN, "<i>" + Strings.HOVER_NO_RHYME + "</i>");
        }
        String letter = rhyme.letter() + mark(info);
        return popup
                .row(Strings.HOVER_RHYMING_PATTERN, "<b>" + Popups.coloured(letter, Theme.rhymeColour(rhyme.letter())) + "</b>")
                .row(Strings.HOVER_ENDS_IN, Popups.escape(ending(info)))
                .row(Strings.HOVER_RHYME, describe(rhyme))
                .wrapped(Strings.HOVER_RHYMES_WITH, partners(rhyme));
    }

    /** "-ness", or the whole word when all of it rhymes ("day"). */
    private static String ending(LineAnalysis info) {
        LineRhyme rhyme = info.rhyme();
        String ending = info.text().substring(rhyme.start(), rhyme.end());
        boolean wholeWord = rhyme.start() == 0 || !Character.isLetter(info.text().charAt(rhyme.start() - 1));
        return wholeWord ? ending : "-" + ending;
    }

    private static String describe(LineRhyme rhyme) {
        return switch (rhyme.kind()) {
            case FULL -> Strings.RHYME_FULL;
            case VOWEL -> Strings.RHYME_VOWEL;
            case CONSONANTS -> Strings.RHYME_CONSONANTS;
            default -> Strings.RHYME_ENDING;
        };
    }

    private static String partners(LineRhyme rhyme) {
        StringBuilder text = new StringBuilder();
        int shown = Math.min(MAX_PARTNERS, rhyme.partners().size());
        for (int i = 0; i < shown; i++) {
            Partner partner = rhyme.partners().get(i);
            if (i > 0) text.append(", ");
            text.append(Popups.escape(Strings.HOVER_PARTNER.formatted(partner.word(), partner.number())));
        }
        int more = rhyme.partners().size() - shown;
        if (more > 0) text.append(", ").append(Strings.HOVER_MORE_PARTNERS.formatted(more));
        return text.toString();
    }
}
