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

package net.cdahmedeh.poetwrite;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Enforces the rule from CLAUDE.md: the engine never touches the UI.
 */
class ArchitectureTest {

    private static final Path SOURCES = Path.of("src/main/java/net/cdahmedeh/poetwrite");
    private static final List<String> ENGINE = List.of("poem", "pronunciation", "analysis", "lexicon", "search", "file", "grammar", "spelling", "generate", "ai");

    @Test
    void engineDoesNotImportSwingOrAwt() throws IOException {
        assertTrue(Files.isDirectory(SOURCES), "run from the project folder");
        List<String> offenders = new ArrayList<>();
        for (String engine : ENGINE) {
            try (Stream<Path> files = Files.walk(SOURCES.resolve(engine))) {
                for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                    String source = Files.readString(file);
                    if (source.contains("import javax.swing") || source.contains("import java.awt")) {
                        offenders.add(SOURCES.relativize(file).toString());
                    }
                }
            }
        }
        assertEquals(List.of(), offenders);
    }
}
