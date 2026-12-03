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

import java.util.Set;

/**
 * Facts about ARPAbet phonemes, the notation CMU uses.
 *
 * Vowels carry a stress digit: 1 primary, 2 secondary, 0 unstressed
 * ("AH0", "EY1"). Consonants have none ("K", "SH").
 */
public final class Phonemes {
    private Phonemes() {}

    private static final Set<String> SIBILANTS = Set.of("S", "Z", "SH", "ZH", "CH", "JH");
    private static final Set<String> VOICELESS = Set.of("P", "T", "K", "F", "TH");

    public static boolean isVowel(String phoneme) {
        char c = phoneme.charAt(0);
        return c == 'A' || c == 'E' || c == 'I' || c == 'O' || c == 'U';
    }

    /** The stress digit of a vowel, or -1 for a consonant. */
    public static int stress(String phoneme) {
        char last = phoneme.charAt(phoneme.length() - 1);
        return Character.isDigit(last) ? last - '0' : -1;
    }

    /** The phoneme without its stress digit: "EY1" becomes "EY". */
    public static String base(String phoneme) {
        char last = phoneme.charAt(phoneme.length() - 1);
        return Character.isDigit(last) ? phoneme.substring(0, phoneme.length() - 1) : phoneme;
    }

    public static int syllables(String[] phonemes) {
        int count = 0;
        for (String p : phonemes) {
            if (isVowel(p)) count++;
        }
        return count;
    }

    /** Hissing and hushing sounds, after which plural -s adds a syllable. */
    static boolean isSibilant(String phoneme) {
        return SIBILANTS.contains(base(phoneme));
    }

    static boolean isVoiceless(String phoneme) {
        return VOICELESS.contains(base(phoneme));
    }
}
