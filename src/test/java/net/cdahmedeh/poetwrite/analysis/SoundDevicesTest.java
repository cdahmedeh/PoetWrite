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

package net.cdahmedeh.poetwrite.analysis;

import net.cdahmedeh.poetwrite.analysis.SoundDevices.Device;
import net.cdahmedeh.poetwrite.analysis.SoundDevices.Echo;
import net.cdahmedeh.poetwrite.poem.PoemParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static net.cdahmedeh.poetwrite.analysis.PoemAnalyzerTest.PRONOUNCER;
import static org.junit.jupiter.api.Assertions.*;

class SoundDevicesTest {

    private static List<Echo> echoes(String line) {
        return PoemAnalyzer.analyze(PoemParser.parse(line + "\n"), PRONOUNCER).lines().get(0).echoes();
    }

    @Test
    void alliterationBySoundNotSpelling() {
        assertTrue(echoes("The city sleeps beneath the rain").contains(
                new Echo(Device.ALLITERATION, "s", List.of("city", "sleeps"))));
        assertTrue(echoes("The quiet things I cannot name").contains(
                new Echo(Device.ALLITERATION, "k", List.of("quiet", "cannot"))));
    }

    @Test
    void smallWordsAndRepeatsDontCount() {
        // "the", "this", "that" start alike but don't make an alliteration;
        // "rose" twice is a repeat, not an echo.
        assertEquals(List.of(), echoes("the rose of this and that rose"));
    }

    @Test
    void assonanceNeedsThreeWords() {
        assertTrue(echoes("Deep green streets beneath").stream()
                .anyMatch(e -> e.device() == Device.ASSONANCE && e.sound().equals("ee")));
        assertTrue(echoes("Deep green").stream().noneMatch(e -> e.device() == Device.ASSONANCE));
    }

    @Test
    void internalRhyme() {
        assertTrue(echoes("The night is dark, the rain will reign").contains(
                new Echo(Device.INTERNAL_RHYME, "-ain", List.of("rain", "reign"))));
    }
}
