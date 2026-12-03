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

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NeuralG2pTest {

    /**
     * The Java port must give exactly what the original Python g2p_en gives,
     * for 1,632 words it was run on.
     */
    @Test
    void matchesTheOriginalPythonModel() throws IOException {
        NeuralG2p model = NeuralG2p.load();
        List<String> differences = new ArrayList<>();
        int total = 0;

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                NeuralG2pTest.class.getResourceAsStream("/pronunciation/neural-reference.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] parts = line.split("\t");
                total++;
                String predicted = String.join(" ", model.predict(parts[0]));
                if (!predicted.equals(parts[1])) differences.add(parts[0] + ": " + predicted + " vs " + parts[1]);
            }
        }

        assertTrue(total > 1500);
        assertEquals(List.of(), differences);
    }
}
