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

package net.cdahmedeh.poetwrite.pronunciation;

import java.util.Arrays;
import java.util.List;

/**
 * How a word sounds, in ARPAbet phonemes, and where that came from.
 */
public record Pronunciation(List<String> phonemes, Source source) {

    public enum Source {
        /** Straight from the CMU dictionary or PoetWrite's own corrections. */
        DICTIONARY,
        /** Built from dictionary pieces: affixes, compounds, spellings, elisions. */
        DERIVED,
        /** Guessed from the spelling by the neural model. */
        PREDICTED
    }

    public Pronunciation {
        phonemes = List.copyOf(phonemes);
    }

    static Pronunciation of(String[] phonemes, Source source) {
        return new Pronunciation(Arrays.asList(phonemes), source);
    }

    public int syllables() {
        return Phonemes.syllables(phonemes.toArray(String[]::new));
    }

    @Override
    public String toString() {
        return String.join(" ", phonemes);
    }
}
