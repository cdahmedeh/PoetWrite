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


package net.cdahmedeh.poetwrite.ai;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Unpacks llama.cpp's releases: .zip on Windows, .tar.gz elsewhere. The
 * tar reader handles what those archives hold: files with their
 * permissions (so the server can run), folders, symbolic links (the
 * libraries' version names) and long names. Nothing is written outside the
 * target folder.
 */
public final class Archives {
    private Archives() {}

    public static void extract(Path archive, Path into) throws IOException {
        Files.createDirectories(into);
        String name = archive.getFileName().toString().toLowerCase();
        if (name.endsWith(".zip")) unzip(archive, into);
        else if (name.endsWith(".tar.gz") || name.endsWith(".tgz")) untar(archive, into);
        else throw new IOException("Can't unpack " + archive.getFileName());
    }

    private static void unzip(Path archive, Path into) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(Files.newInputStream(archive)))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                Path target = inside(into, entry.getName());
                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(zip, target, StandardCopyOption.REPLACE_EXISTING);
                    makeExecutable(target, entry.getName());
                }
            }
        }
    }

    private static void untar(Path archive, Path into) throws IOException {
        try (InputStream in = new BufferedInputStream(new GZIPInputStream(Files.newInputStream(archive)))) {
            byte[] header = new byte[512];
            String longName = null;
            Map<String, String> pax = new HashMap<>();
            while (readFully(in, header)) {
                if (isZero(header)) break;
                String name = text(header, 0, 100);
                String prefix = text(header, 345, 155);
                if (!prefix.isEmpty()) name = prefix + "/" + name;
                int mode = (int) octal(header, 100, 8);
                long size = octal(header, 124, 12);
                char type = (char) header[156];
                String link = text(header, 157, 100);
                byte[] data = null;
                if (type == 'L' || type == 'x' || type == 'K') data = readBytes(in, size);

                if (type == 'L') {                       // GNU long name for the next entry
                    longName = new String(data, StandardCharsets.UTF_8).replace("\0", "");
                    continue;
                }
                if (type == 'x') {                       // pax: path= and linkpath= for the next entry
                    pax = paxRecords(data);
                    continue;
                }
                if (type == 'K' || type == 'g') {
                    if (type == 'g') skip(in, size);
                    continue;
                }
                if (longName != null) { name = longName; longName = null; }
                if (pax.containsKey("path")) name = pax.get("path");
                if (pax.containsKey("linkpath")) link = pax.get("linkpath");
                pax = new HashMap<>();

                Path target = inside(into, name);
                switch (type) {
                    case '5' -> Files.createDirectories(target);
                    case '2' -> {
                        Files.createDirectories(target.getParent());
                        inside(target.getParent(), link);       // links stay inside too
                        Files.deleteIfExists(target);
                        try {
                            Files.createSymbolicLink(target, Path.of(link));
                        } catch (UnsupportedOperationException | IOException e) {
                            // No symlinks here: copy what it points to later, if it's there.
                            Path source = target.getParent().resolve(link);
                            if (Files.exists(source)) Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
                        }
                    }
                    case '0', '\0', '7' -> {
                        Files.createDirectories(target.getParent());
                        try (InputStream entry = new Limited(in, size)) {
                            Files.copy(entry, target, StandardCopyOption.REPLACE_EXISTING);
                        }
                        skip(in, padding(size));
                        if ((mode & 0111) != 0) makeExecutable(target, null);
                        continue;
                    }
                    default -> { }
                }
                skip(in, size + padding(size));
            }
        }
    }

    /** A path in the archive, refused if it would land outside the target folder. */
    static Path inside(Path into, String name) throws IOException {
        Path target = into.resolve(name).normalize();
        if (!target.startsWith(into.normalize())) throw new IOException("Refusing to unpack outside the folder: " + name);
        return target;
    }

    private static void makeExecutable(Path file, String name) {
        try {
            if (name != null && !(name.endsWith("llama-server") || name.endsWith(".so") || name.endsWith(".dylib"))) return;
            Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(file);
            permissions.add(PosixFilePermission.OWNER_EXECUTE);
            permissions.add(PosixFilePermission.GROUP_EXECUTE);
            permissions.add(PosixFilePermission.OTHERS_EXECUTE);
            Files.setPosixFilePermissions(file, permissions);
        } catch (UnsupportedOperationException | IOException e) {
            // Windows: no such permission.
        }
    }

    private static Map<String, String> paxRecords(byte[] data) {
        Map<String, String> records = new HashMap<>();
        String text = new String(data, StandardCharsets.UTF_8);
        int at = 0;
        while (at < text.length()) {
            int space = text.indexOf(' ', at);
            if (space < 0) break;
            int length;
            try {
                length = Integer.parseInt(text.substring(at, space));
            } catch (NumberFormatException e) {
                break;
            }
            String body = text.substring(space + 1, Math.min(text.length(), at + length - 1));
            int equals = body.indexOf('=');
            if (equals > 0) records.put(body.substring(0, equals), body.substring(equals + 1));
            at += length;
        }
        return records;
    }

    private static boolean readFully(InputStream in, byte[] buffer) throws IOException {
        int done = 0;
        while (done < buffer.length) {
            int n = in.read(buffer, done, buffer.length - done);
            if (n < 0) return false;
            done += n;
        }
        return true;
    }

    private static byte[] readBytes(InputStream in, long size) throws IOException {
        byte[] data = new byte[(int) size];
        if (!readFully(in, data)) throw new IOException("Archive ends early");
        skip(in, padding(size));
        return data;
    }

    private static void skip(InputStream in, long n) throws IOException {
        while (n > 0) {
            long skipped = in.skip(n);
            if (skipped <= 0) {
                if (in.read() < 0) throw new IOException("Archive ends early");
                skipped = 1;
            }
            n -= skipped;
        }
    }

    private static long padding(long size) {
        return (512 - size % 512) % 512;
    }

    private static boolean isZero(byte[] block) {
        for (byte b : block) if (b != 0) return false;
        return true;
    }

    private static String text(byte[] header, int at, int length) {
        int end = at;
        while (end < at + length && header[end] != 0) end++;
        return new String(header, at, end - at, StandardCharsets.UTF_8).strip();
    }

    private static long octal(byte[] header, int at, int length) {
        String s = text(header, at, length).trim();
        return s.isEmpty() ? 0 : Long.parseLong(s, 8);
    }

    /** At most {@code limit} bytes of a stream, without closing it. */
    private static final class Limited extends InputStream {
        private final InputStream in;
        private long left;

        Limited(InputStream in, long limit) {
            this.in = in;
            this.left = limit;
        }

        @Override
        public int read() throws IOException {
            if (left <= 0) return -1;
            int b = in.read();
            if (b >= 0) left--;
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (left <= 0) return -1;
            int n = in.read(b, off, (int) Math.min(len, left));
            if (n > 0) left -= n;
            return n;
        }

        @Override
        public void close() throws IOException {
            while (left > 0 && read() >= 0) { }   // leave the stream at the entry's end
        }
    }
}
