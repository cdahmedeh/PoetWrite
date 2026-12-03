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

    /** Whether there's another pane after this chain; if not, the chain is complete. */
    boolean hasNext(List<Choice> chain);

    /** Whether the pane after this chain has a text field to search with. */
    boolean searches(List<Choice> chain);

    /**
     * The rows of the pane after this chain, for what's typed in its field
     * ("" without one). May answer later; the wizard shows "Searching..."
     * until then. Call {@code deliver} on the UI thread.
     */
    void rows(List<Choice> chain, String typed, Consumer<List<Choice>> deliver);

    /** The chain is complete. */
    void finish(List<Choice> chain);

    /** The wizard was closed without finishing. */
    void cancel();
}
