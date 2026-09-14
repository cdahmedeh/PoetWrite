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

package net.cdahmedeh.poetwrite.query.interfaces;

/**
 * Where a QueryParameter comes from. Works out what a step leaves behind when
 * the user picks it.
 *
 * The pattern group step does this by hand, inside its command, by putting the
 * parameter on itself before returning its children. That works, but it means
 * any step wanting to leave a parameter behind has to have a command, even
 * when its children are a plain static list. "previous line" is exactly that
 * case.
 *
 * So declare it instead, next to the preview and the steps, and let
 * QueryStep.resolve() deal with it.
 *
 *   step("previous line")
 *       .preview(s -> lineText(previousLine(), "No Previous Line"))
 *       .parameter(s -> targetLine(previousLine()))
 *       .steps(relationshipsSteps())
 *
 * Return null when there's nothing to contribute. "No previous line" is a real
 * answer, and I'd rather have no parameter at all than an empty one sitting
 * there for the final query to squint at.
 *
 * VERY IMPORTANT: BLOCKING, same as everything else around here. resolve()
 *                 calls it, and resolve() is already on the TaskBus.
 */
@FunctionalInterface
public interface QuerySource {
    QueryParameter get(QueryStep step);
}