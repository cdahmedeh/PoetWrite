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

import java.util.List;
import java.util.function.Consumer;

/**
 * What a {@link QueryWizard} asks: which rows each pane has, and what to do
 * once the chain of choices is complete. The wizard handles the looks and
 * the keys; the flow decides the content.
 *
 * A pane is described by the chain of choices made before it: the empty
 * chain for the first pane, then one more choice for each pane after.
 */
interface WizardFlow {

    /**
     * One row of a pane.
     *
     * @param label   what the row says
     * @param icon    resource path of an SVG icon, or null
     * @param enabled whether it can be chosen; disabled rows are status
     *                text, like "no rhymes found"
     * @param muted   drawn in a quieter colour, for weaker options
     * @param value   whatever the flow needs to remember about this choice
     * @param preview HTML fragment for the box next to the pane while this
     *                row is highlighted, or null for no box
     * @param detail  short grey text at the row's right edge, or null: how
     *                strongly a suggestion rhymes, "2~"
     */
    record Choice(String label, String icon, boolean enabled, boolean muted, Object value, String preview,
                  String detail) {

        static Choice of(String label, Object value) {
            return new Choice(label, null, true, false, value, null, null);
        }

        static Choice status(String label) {
            return new Choice(label, null, false, false, null, null, null);
        }

        /** A thin line between groups of rows; it can't be chosen. */
        static Choice separator() {
            return new Choice("", null, false, false, SEPARATOR, null, null);
        }

        boolean isSeparator() {
            return value == SEPARATOR;
        }

        Choice withIcon(String icon) {
            return new Choice(label, icon, enabled, muted, value, preview, detail);
        }

        Choice withPreview(String preview) {
            return new Choice(label, icon, enabled, muted, value, preview, detail);
        }

        Choice withDetail(String detail) {
            return new Choice(label, icon, enabled, muted, value, preview, detail);
        }

        Choice asMuted() {
            return new Choice(label, icon, enabled, true, value, preview, detail);
        }
    }

    /** The value of a separator row. */
    Object SEPARATOR = new Object();

    /**
     * The value of a row that, chosen, fills its own pane again rather than
     * going on: "generate more". Runs {@code before} first.
     */
    record Refresh(Runnable before) {}

    /**
     * A row's value that can be highlighted, to read its preview and see
     * it in the poem, but not chosen: something still being written.
     */
    interface Inert {}

    /** The plainest inert value, for a row that's only to be read. */
    Inert INERT = new Inert() {};

    static boolean inert(Object value) {
        return value instanceof Inert;
    }

    /** Whether the pane after this chain is wide, for rows of whole lines. */
    default boolean wide(List<Choice> chain) {
        return false;
    }

    /**
     * Whether the pane after this chain's field is for writing a few words
     * (a topic, a question) rather than looking up one: it's wider, so
     * they fit.
     */
    default boolean writing(List<Choice> chain) {
        return false;
    }

    /** Whether there's another pane after this chain; if not, the chain is complete. */
    boolean hasNext(List<Choice> chain);

    /** Whether the pane after this chain has a text field to search with. */
    boolean searches(List<Choice> chain);

    /**
     * The grey hint in that field while it's empty: what to type there,
     * "a topic, like sad about trees...".
     */
    default String placeholder(List<Choice> chain) {
        return Strings.WIZARD_PLACEHOLDER;
    }

    /**
     * The rows of the pane after this chain, for what's typed in its field
     * ("" without one). May answer later; the wizard shows "Searching..."
     * until then. Call {@code deliver} on the UI thread.
     */
    void rows(List<Choice> chain, String typed, Consumer<List<Choice>> deliver);

    /**
     * What the last choice of this chain would do to the poem: the editor
     * shows it faded while the row is highlighted, and the wizard makes it
     * when the row is chosen, before {@link #finish}. Null for nothing.
     * Called with the poem as it is, without any preview in it.
     */
    default Edit edit(List<Choice> chain) {
        return null;
    }

    /** A row was highlighted (the last of the chain): show what it points at, if anything. */
    default void highlighted(List<Choice> chain) {
    }

    /**
     * What the footer of the preview box says for this highlighted row, or
     * null for the wizard's own ("Enter to apply, Esc to discard" for a
     * row with an edit).
     */
    default String hint(List<Choice> chain) {
        return null;
    }

    /** The chain is complete. */
    void finish(List<Choice> chain);

    /** A pane was taken away (going back): stop any work for it. */
    default void paneClosed() {
    }

    /** Escape: the wizard closes without finishing. */
    void cancel();

    /**
     * The wizard has gone, for whatever reason: finished, cancelled, or
     * closed because the poem was clicked. Stop all work.
     */
    default void closed() {
    }
}
