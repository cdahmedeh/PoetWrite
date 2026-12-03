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

package net.cdahmedeh.poetwrite.file;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class PoemFileTest {

    @TempDir
    Path folder;

    @Test
    void untitledHasNoPathAndIsUnmodifiedWhenEmpty() {
        PoemFile file = PoemFile.untitled();

        assertTrue(file.isUntitled());
        assertEquals("Untitled", file.displayName());
        assertFalse(file.isModified(""));
        assertTrue(file.isModified("Petrified"));
    }

    @Test
    void readsUnixLineEndingsAndWritesThemBack() throws IOException {
        Path path = folder.resolve("unix.poem");
        Files.writeString(path, "Petrified,\nHorrified,\n");

        PoemFile file = PoemFile.read(path);
        assertEquals("Petrified,\nHorrified,\n", file.text());
        assertEquals("\n", file.lineSeparator());

        file.write(path, "Bewitched,\n");
        assertEquals("Bewitched,\n", Files.readString(path));
    }

    @Test
    void keepsWindowsLineEndings() throws IOException {
        Path path = folder.resolve("windows.poem");
        Files.writeString(path, "How can I live?\r\nWhen eventual\r\n");

        PoemFile file = PoemFile.read(path);
        assertEquals("How can I live?\nWhen eventual\n", file.text());
        assertEquals("\r\n", file.lineSeparator());

        file.write(path, "one\ntwo");
        assertEquals("one\r\ntwo", Files.readString(path));
    }

    @Test
    void keepsTheByteOrderMark() throws IOException {
        Path path = folder.resolve("bom.poem");
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] body = "Fixated, I am,".getBytes(StandardCharsets.UTF_8);
        Files.write(path, concat(bom, body));

        PoemFile file = PoemFile.read(path);
        assertEquals("Fixated, I am,", file.text());
        assertTrue(file.byteOrderMark());

        file.write(path, "melting away");
        byte[] written = Files.readAllBytes(path);
        assertArrayEquals(concat(bom, "melting away".getBytes(StandardCharsets.UTF_8)), written);
    }

    @Test
    void refusesFilesThatAreNotUtf8() throws IOException {
        Path path = folder.resolve("latin1.txt");
        Files.write(path, new byte[]{'c', 'a', 'f', (byte) 0xE9});

        assertThrows(CharacterCodingException.class, () -> PoemFile.read(path));
    }

    @Test
    void writingReturnsTheNewStateAndClearsModified() throws IOException {
        Path path = folder.resolve("new.poem");
        PoemFile saved = PoemFile.untitled().write(path, "The past is gone by");

        assertEquals(path, saved.path());
        assertEquals("new.poem", saved.displayName());
        assertFalse(saved.isModified("The past is gone by"));
        assertTrue(saved.isModified("The past is gone by, when will I forget?"));
    }

    @Test
    void modifiedIgnoresLineEndingDifferences() throws IOException {
        Path path = folder.resolve("crlf.poem");
        Files.writeString(path, "a\r\nb");

        PoemFile file = PoemFile.read(path);
        assertFalse(file.isModified("a\nb"));
    }

    @Test
    void savingLeavesNoTemporaryFilesBehind() throws IOException {
        Path path = folder.resolve("clean.poem");
        PoemFile.untitled().write(path, "first");
        PoemFile.read(path).write(path, "second");

        try (Stream<Path> files = Files.list(folder)) {
            assertEquals(1, files.count());
        }
        assertEquals("second", Files.readString(path));
    }

    @Test
    void detectsTheFirstLineEnding() {
        assertEquals("\n", PoemFile.detectLineSeparator("a\nb\r\n"));
        assertEquals("\r\n", PoemFile.detectLineSeparator("a\r\nb\n"));
        assertEquals("\r", PoemFile.detectLineSeparator("a\rb"));
        assertEquals(System.lineSeparator(), PoemFile.detectLineSeparator("one line"));
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] result = new byte[a.length + b.length];
        System.arraycopy(a, 0, result, 0, a.length);
        System.arraycopy(b, 0, result, a.length, b.length);
        return result;
    }
}
