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

import net.cdahmedeh.poetwrite.analysis.Meter.Scansion;
import net.cdahmedeh.poetwrite.analysis.PoemAnalysis.LineAnalysis;
import net.cdahmedeh.poetwrite.poem.PoemParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static net.cdahmedeh.poetwrite.analysis.PoemAnalyzerTest.PRONOUNCER;
import static org.junit.jupiter.api.Assertions.*;

class MeterTest {

    /** Each line's meter name, or "-" for none. */
    private static List<String> meters(String poem) {
        return PoemAnalyzer.analyze(PoemParser.parse(poem), PRONOUNCER).lines().stream()
                .filter(l -> l.meter() != null)
                .map(l -> l.meter().name() == null ? "-" : l.meter().name())
                .toList();
    }

    @Test
    void iambic() {
        assertEquals(List.of("iambic tetrameter", "iambic tetrameter"),
                meters("The city sleeps beneath the rain,\nIts windows glow against the night.\n"));
        assertEquals(List.of("iambic pentameter", "iambic pentameter"),
                meters("Shall I compare thee to a summer's day?\nRough winds do shake the darling buds of May,\n"));
    }

    @Test
    void trochaicCatalectic() {
        assertEquals(List.of("trochaic tetrameter, catalectic", "trochaic tetrameter, catalectic"),
                meters("Tyger Tyger, burning bright,\nIn the forests of the night;\n"));
    }

    @Test
    void anapestic() {
        assertEquals(List.of("anapestic tetrameter"),
                meters("Not a creature was stirring, not even a mouse;\n"));
    }

    @Test
    void stanzaSettlesATie() {
        // Alone, "Half a league, half a league" fits anapests as well as
        // dactyls; the stanza is dactylic.
        assertEquals(List.of("dactylic dimeter", "dactylic dimeter, catalectic",
                        "dactylic trimeter, catalectic", "dactylic dimeter, catalectic"),
                meters("Half a league, half a league,\nHalf a league onward,\nAll in the valley of Death\nRode the six hundred.\n"));
    }

    @Test
    void reading() {
        LineAnalysis line = PoemAnalyzer.analyze(PoemParser.parse("The city sleeps beneath the rain\n"), PRONOUNCER)
                .lines().get(0);
        Scansion meter = line.meter();
        assertEquals("x / x / x / x /", meter.marks());
        assertEquals("the CIT·y SLEEPS be·NEATH the RAIN", meter.reading(List.of(1, 2, 1, 2, 1, 1)));
    }

    @Test
    void irregularLineHasNoMeter() {
        assertEquals(List.of("-"), meters("in the likeness of a glacier moved only by the ocean's currents\n"));
    }
}
