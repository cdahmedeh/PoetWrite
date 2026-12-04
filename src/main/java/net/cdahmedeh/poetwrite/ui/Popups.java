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

import java.awt.*;

/**
 * Builds the HTML for hover popups and wizard previews, so they all look
 * alike: an optional bold heading (with a grey note beside it, like a
 * dictionary's "dark  adjective"), then one line per property, a grey label
 * and its value side by side:
 * <pre>
 *   dark  adjective
 *
 *   Meaning        1. devoid of light
 *   Opposite       light
 *
 *   Pronunciation  DAHRK
 *   Syllables      1 · dark
 * </pre>
 * Labels line up in a column. Long values ({@link #wrapped}) wrap within
 * theirs. {@link #section} leaves a small gap before the next row, to group
 * related properties.
 */
final class Popups {

    private final StringBuilder heading = new StringBuilder();
    private final StringBuilder rows = new StringBuilder();
    private final int valueWidth;
    private boolean gap;

    /** For hover popups. */
    Popups() {
        this(Theme.POPUP_VALUE_WIDTH);
    }

    /** For the wizard's narrower preview box. */
    static Popups preview() {
        return new Popups(Theme.WIZARD_PREVIEW_VALUE_WIDTH);
    }

    private Popups(int valueWidth) {
        this.valueWidth = valueWidth;
    }

    /** A bold heading at the top. */
    Popups heading(String text) {
        return heading(text, null);
    }

    /** A bold heading with a grey note beside it, or none if null. The note is HTML. */
    Popups heading(String text, String note) {
        heading.append("<b>").append(escape(text)).append("</b>");
        if (note != null) heading.append("&nbsp;&nbsp;").append(grey("<i>" + note + "</i>"));
        gap = true;
        return this;
    }

    /**
     * A bold heading for a group further down, across both columns, with
     * a note beside it (HTML) or none: for a popup that's about more than
     * one thing, like a word that's also part of a metaphor.
     */
    Popups subheading(String text, String note) {
        if (gap && !rows.isEmpty()) rows.append("<tr><td height='").append(Theme.POPUP_SECTION_GAP).append("'></td><td></td></tr>");
        gap = false;
        rows.append("<tr><td colspan='2' nowrap><b>").append(escape(text)).append("</b>");
        if (note != null) rows.append("&nbsp;&nbsp;").append(note);
        rows.append("</td></tr>");
        return this;
    }

    /** A label and a short value on one line. The value is HTML; escape any user text in it. */
    Popups row(String label, String value) {
        return add(label, value);
    }

    /** A label and a value that may be long: it wraps in its column. */
    Popups wrapped(String label, String value) {
        return add(label, "<div style='width:" + valueWidth + "px'>" + value + "</div>");
    }

    /** Plain text across both columns, wrapping: a description rather than a property. */
    Popups paragraph(String html) {
        rows.append("<tr><td colspan='2'><div style='width:").append(valueWidth + Theme.POPUP_LABEL_WIDTH)
                .append("px'>").append(html).append("</div></td></tr>");
        return this;
    }

    /** Leaves a small gap before the next row, so the rows after it read as a group. */
    Popups section() {
        if (!rows.isEmpty()) gap = true;
        return this;
    }

    private Popups add(String label, String value) {
        if (gap) {
            rows.append("<tr><td height='").append(Theme.POPUP_SECTION_GAP).append("'></td><td></td></tr>");
            gap = false;
        }
        rows.append("<tr><td valign='top' nowrap>").append(grey(label)).append("&nbsp;&nbsp;&nbsp;</td>")
                .append("<td valign='top'>").append(value).append("</td></tr>");
        return this;
    }

    String build() {
        return "<html>" + fragment() + "</html>";
    }

    /** The content without the html element, for embedding in a larger label. */
    String fragment() {
        String table = rows.isEmpty() ? "" : "<table cellspacing='0' cellpadding='1'>" + rows + "</table>";
        return heading + table;
    }

    static String grey(String text) {
        return "<font color='" + hex(Theme.POPUP_LABEL) + "'>" + text + "</font>";
    }

    static String coloured(String text, Color colour) {
        return "<font color='" + hex(colour) + "'>" + text + "</font>";
    }

    static String hex(Color colour) {
        return String.format("#%06X", colour.getRGB() & 0xFFFFFF);
    }

    static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
