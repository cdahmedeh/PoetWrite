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

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.function.BooleanSupplier;

/**
 * Downloads a file into place: into "name.part" first, picking up where it
 * stopped if that's there (an HTTP range request), checking its SHA-256
 * when one is known, and only then moving it to its name. A file that
 * fails the check is deleted, never used.
 */
public final class Downloader {

    /** Told how a download is going. */
    public interface Progress {
        void bytes(long done, long total);
    }

    private static final int BUFFER = 1 << 16;
    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(20))
            .build();

    /** GETs a small text, like a listing. */
    public String text(URI uri) throws IOException {
        HttpRequest request = HttpRequest.newBuilder(uri).header("User-Agent", "PoetWrite")
                .header("Accept", "application/json").timeout(Duration.ofSeconds(30)).GET().build();
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) throw new IOException(uri.getHost() + " answered " + response.statusCode());
            return response.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", e);
        }
    }

    /**
     * Downloads {@code uri} to {@code target}.
     *
     * @param total  the size if known, else 0
     * @param sha256 the expected SHA-256 in hex, or null to skip the check
     * @return false if cancelled (the partial file stays, to resume)
     */
    public boolean download(URI uri, Path target, long total, String sha256, Progress progress, BooleanSupplier cancelled)
            throws IOException {
        Files.createDirectories(target.getParent());
        Path part = target.resolveSibling(target.getFileName() + ".part");
        long have = Files.exists(part) ? Files.size(part) : 0;

        HttpRequest.Builder builder = HttpRequest.newBuilder(uri).header("User-Agent", "PoetWrite").GET();
        if (have > 0) builder.header("Range", "bytes=" + have + "-");
        HttpResponse<InputStream> response;
        try {
            response = http.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", e);
        }
        int status = response.statusCode();
        if (status == 416 && total > 0 && have >= total) {
            response.body().close();    // already whole
        } else {
            if (status == 200) have = 0;           // the server started over
            else if (status != 206) {
                response.body().close();
                throw new IOException(uri.getHost() + " answered " + status + " for " + target.getFileName());
            }
            long length = response.headers().firstValueAsLong("Content-Length").orElse(-1);
            if (total <= 0 && length > 0) total = have + length;
            try (InputStream in = response.body();
                 OutputStream out = Files.newOutputStream(part, StandardOpenOption.CREATE,
                         have > 0 ? StandardOpenOption.APPEND : StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
                byte[] buffer = new byte[BUFFER];
                long done = have;
                long lastReport = 0;
                int n;
                while ((n = in.read(buffer)) >= 0) {
                    if (cancelled.getAsBoolean()) return false;
                    out.write(buffer, 0, n);
                    done += n;
                    if (done - lastReport > (1 << 20) || n == 0) {
                        progress.bytes(done, total);
                        lastReport = done;
                    }
                }
                progress.bytes(done, total);
            }
        }

        if (sha256 != null && !sha256.isBlank()) {
            String actual = sha256(part, cancelled);
            if (actual == null) return false;
            if (!actual.equalsIgnoreCase(sha256.strip())) {
                Files.deleteIfExists(part);
                throw new IOException(target.getFileName() + " didn't match its published SHA-256 and was deleted. "
                        + "Expected " + sha256 + ", got " + actual + ".");
            }
        }
        Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
        return true;
    }

    /** A file's SHA-256 in hex, or null if cancelled. */
    public static String sha256(Path file, BooleanSupplier cancelled) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[BUFFER];
            int n;
            while ((n = in.read(buffer)) >= 0) {
                if (cancelled.getAsBoolean()) return null;
                digest.update(buffer, 0, n);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
