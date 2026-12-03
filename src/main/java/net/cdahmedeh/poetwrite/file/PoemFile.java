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

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;

/**
 * A poem as it was last read from or written to disk.
 *
 * Immutable. Opening or saving gives you a new PoemFile rather than changing
 * this one. The editor's live text is never stored here; the window compares
 * its text against {@link #text()} to know whether there are unsaved changes.
 *
 * The text is always kept with "\n" line endings, which is what Swing's text
 * components use. The file's original line separator and byte order mark are
 * remembered so that saving writes the file back the way it came in.
 *
 * No Swing in here. This class is meant to be tested on its own.
 *
 * @param path          where the file lives, or null if it was never saved
 * @param text          the saved text, with "\n" line endings
 * @param lineSeparator the separator to use when writing ("\n", "\r\n" or "\r")
 * @param byteOrderMark whether the file starts with a UTF-8 byte order mark
 */
public record PoemFile(Path path, String text, String lineSeparator, boolean byteOrderMark) {

    public static final String EXTENSION = "poem";
    public static final String UNTITLED_NAME = "Untitled";

    private static final byte[] UTF8_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    /**
     * A new poem that has never been saved.
     */
    public static PoemFile untitled() {
        return new PoemFile(null, "", System.lineSeparator(), false);
    }

    /**
     * Reads a file as UTF-8.
     *
     * Fails with a {@link CharacterCodingException} if the file isn't valid
     * UTF-8, rather than silently replacing characters and then writing the
     * damage back on the next save.
     */
    public static PoemFile read(Path path) throws IOException {
        byte[] bytes = Files.readAllBytes(path);

        boolean bom = startsWithBom(bytes);
        if (bom) {
            bytes = Arrays.copyOfRange(bytes, UTF8_BOM.length, bytes.length);
        }

        String raw = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString();

        return new PoemFile(path, normalize(raw), detectLineSeparator(raw), bom);
    }

    /**
     * Writes the editor's text to a file and returns the PoemFile that now
     * describes it. Keeps this file's line separator and byte order mark.
     *
     * The text goes to a temporary file in the same folder first, which is
     * then moved over the target. If anything fails part-way, the original
     * file is left as it was.
     */
    public PoemFile write(Path target, String editorText) throws IOException {
        String saved = normalize(editorText);

        String onDisk = lineSeparator.equals("\n") ? saved : saved.replace("\n", lineSeparator);
        byte[] body = onDisk.getBytes(StandardCharsets.UTF_8);
        byte[] bytes = byteOrderMark ? concat(UTF8_BOM, body) : body;

        Path absolute = target.toAbsolutePath();
        Path temp = Files.createTempFile(absolute.getParent(), "." + absolute.getFileName(), ".tmp");
        try {
            Files.write(temp, bytes);
            try {
                Files.move(temp, absolute, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }

        return new PoemFile(target, saved, lineSeparator, byteOrderMark);
    }

    public boolean isUntitled() {
        return path == null;
    }

    /**
     * Whether the editor's text differs from what's on disk. Undoing back to
     * the saved text counts as unmodified again.
     */
    public boolean isModified(String editorText) {
        return !text.equals(normalize(editorText));
    }

    /**
     * The name shown in the title bar and in prompts.
     */
    public String displayName() {
        return isUntitled() ? UNTITLED_NAME : path.getFileName().toString();
    }

    // -------------------------------------------------------------------------

    /**
     * Turns any mix of "\r\n" and "\r" into "\n".
     */
    static String normalize(String text) {
        return text.replace("\r\n", "\n").replace('\r', '\n');
    }

    /**
     * Uses the first line ending found in the file. Files without any line
     * break get the platform's separator, same as a new file would.
     */
    static String detectLineSeparator(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n') {
                return "\n";
            }
            if (c == '\r') {
                boolean crlf = i + 1 < text.length() && text.charAt(i + 1) == '\n';
                return crlf ? "\r\n" : "\r";
            }
        }
        return System.lineSeparator();
    }

    private static boolean startsWithBom(byte[] bytes) {
        return bytes.length >= UTF8_BOM.length
                && bytes[0] == UTF8_BOM[0]
                && bytes[1] == UTF8_BOM[1]
                && bytes[2] == UTF8_BOM[2];
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] result = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, result, a.length, b.length);
        return result;
    }
}
