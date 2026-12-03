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

/**
 * The tagger's link to RiTa (https://rednoise.org/rita, GPLv3). The only
 * class that uses RiTa directly.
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
}
