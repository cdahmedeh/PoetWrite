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

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/** The AI runtime's plumbing: JSON, the chat protocol, downloads, unpacking, picking a build. */
class AiRuntimeTest {

    // ---- JSON ------------------------------------------------------------------

    @Test
    void jsonRoundTrips() {
        Object parsed = Json.parse("{\"a\":[1,2.5,\"x\\n\\u00e9\"],\"b\":{\"c\":true,\"d\":null}}");
        assertEquals("x\né", Json.string(parsed, "a", 2));
        assertEquals(2.5, Json.number(parsed, 0, "a", 1), 0.0);
        assertEquals(Boolean.TRUE, Json.get(parsed, "b", "c"));
        assertEquals("{\"a\":[1,2.5,\"x\\né\"],\"b\":{\"c\":true,\"d\":null}}", Json.write(parsed));
        assertThrows(IllegalArgumentException.class, () -> Json.parse("{\"a\":}"));
    }

    // ---- The chat protocol -----------------------------------------------------

    /** A stand-in for llama.cpp's server: streams a reply in pieces, as server-sent events. */
    private static HttpServer chatServer(List<String> pieces, List<String> bodies) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/health", exchange -> {
            byte[] ok = "{\"status\":\"ok\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, ok.length);
            exchange.getResponseBody().write(ok);
            exchange.close();
        });
        server.createContext("/v1/chat/completions", exchange -> {
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream out = exchange.getResponseBody()) {
                for (String piece : pieces) {
                    String event = Json.write(Map.of("choices", List.of(Map.of("delta", Map.of("content", piece)))));
                    out.write(("data: " + event + "\n\n").getBytes(StandardCharsets.UTF_8));
                    out.flush();
                }
                out.write("data: [DONE]\n\n".getBytes(StandardCharsets.UTF_8));
            }
        });
        server.start();
        return server;
    }

    @Test
    void chatStreamsTheReplyInPieces() throws IOException {
        List<String> bodies = new ArrayList<>();
        HttpServer server = chatServer(List.of("The ", "lanterns ", "burn"), bodies);
        try {
            ChatClient client = new ChatClient(URI.create("http://127.0.0.1:" + server.getAddress().getPort()), "gemma3:4b");
            assertTrue(client.ready());
            List<String> pieces = new ArrayList<>();
            String reply = client.reply(List.of(Chat.Message.user("Write a line")), Chat.Options.of(0.8, 50), pieces::add, () -> false);
            assertEquals("The lanterns burn", reply);
            assertEquals(List.of("The ", "lanterns ", "burn"), pieces);
            Object body = Json.parse(bodies.get(0));
            assertEquals(Boolean.TRUE, Json.get(body, "stream"));
            assertEquals("Write a line", Json.string(body, "messages", 0, "content"));
            assertEquals("gemma3:4b", Json.string(body, "model"));
            assertEquals(50.0, Json.number(body, 0, "max_tokens"), 0.0);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void chatStopsWhenCancelled() throws IOException {
        HttpServer server = chatServer(List.of("one ", "two ", "three"), new ArrayList<>());
        try {
            ChatClient client = new ChatClient(URI.create("http://127.0.0.1:" + server.getAddress().getPort()), null);
            List<String> pieces = new ArrayList<>();
            String reply = client.reply(List.of(Chat.Message.user("x")), Chat.Options.of(0.8, 50), pieces::add, () -> pieces.size() >= 1);
            assertEquals("one ", reply);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void aServerThatIsntThereSaysSo() {
        ChatClient client = new ChatClient(URI.create("http://127.0.0.1:9"), null);
        assertFalse(client.ready());
        IOException e = assertThrows(IOException.class, () -> client.reply(List.of(Chat.Message.user("x")), Chat.Options.of(0.8, 5), s -> { }, () -> false));
        assertTrue(e.getMessage().contains("isn't running"), e.getMessage());
    }

    // ---- Downloads -------------------------------------------------------------

    /** Serves a file, with range requests, like Hugging Face and GitHub do. */
    private static HttpServer fileServer(byte[] data) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/file", exchange -> {
            String range = exchange.getRequestHeaders().getFirst("Range");
            int from = range == null ? 0 : Integer.parseInt(range.replaceAll("[^0-9]", ""));
            if (range != null) exchange.getResponseHeaders().add("Content-Range", "bytes " + from + "-" + (data.length - 1) + "/" + data.length);
            exchange.sendResponseHeaders(range == null ? 200 : 206, data.length - from);
            exchange.getResponseBody().write(data, from, data.length - from);
            exchange.close();
        });
        server.start();
        return server;
    }

    @Test
    void downloadsResumeAndAreChecked() throws IOException {
        byte[] data = new byte[300_000];
        for (int i = 0; i < data.length; i++) data[i] = (byte) (i * 31);
        Path folder = Files.createTempDirectory("dl");
        Path source = folder.resolve("source.bin");
        Files.write(source, data);
        String sha = Downloader.sha256(source, () -> false);
        HttpServer server = fileServer(data);
        try {
            URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/file");
            Path target = folder.resolve("model.gguf");
            // Half of it already there, as if the last try stopped.
            Files.write(folder.resolve("model.gguf.part"), java.util.Arrays.copyOf(data, 100_000));
            long[] last = new long[2];
            assertTrue(new Downloader().download(uri, target, data.length, sha, (done, total) -> { last[0] = done; last[1] = total; }, () -> false));
            assertArrayEquals(data, Files.readAllBytes(target));
            assertEquals(data.length, last[0]);
            assertFalse(Files.exists(folder.resolve("model.gguf.part")));

            Path bad = folder.resolve("bad.gguf");
            IOException e = assertThrows(IOException.class, () -> new Downloader().download(uri, bad, data.length, "00".repeat(32), (d, t) -> { }, () -> false));
            assertTrue(e.getMessage().contains("SHA-256"));
            assertFalse(Files.exists(bad));
            assertFalse(Files.exists(folder.resolve("bad.gguf.part")));
        } finally {
            server.stop(0);
        }
    }

    // ---- Unpacking ---------------------------------------------------------------

    @Test
    void unzipsWindowsBuilds() throws IOException {
        Path folder = Files.createTempDirectory("zip");
        Path zip = folder.resolve("llama-b1-bin-win-cpu-x64.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("llama-server.exe"));
            out.write("MZ".getBytes());
            out.putNextEntry(new ZipEntry("ggml.dll"));
            out.write("dll".getBytes());
        }
        Archives.extract(zip, folder.resolve("out"));
        assertEquals(folder.resolve("out/llama-server.exe"), Setup.findServer(folder.resolve("out")));
    }

    @Test
    void untarsLinuxAndMacBuildsWithTheirLinks() throws IOException {
        Path folder = Files.createTempDirectory("tar");
        Path tar = folder.resolve("llama-b1-bin-ubuntu-x64.tar.gz");
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        tarEntry(raw, "llama-b1/", '5', 0755, new byte[0], "");
        tarEntry(raw, "llama-b1/llama-server", '0', 0755, "#!elf".getBytes(), "");
        tarEntry(raw, "llama-b1/libllama.so.1", '0', 0644, "lib".getBytes(), "");
        tarEntry(raw, "llama-b1/libllama.so", '2', 0777, new byte[0], "libllama.so.1");
        raw.write(new byte[1024]);
        try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(tar))) {
            out.write(raw.toByteArray());
        }
        Path into = folder.resolve("out");
        Archives.extract(tar, into);
        Path server = Setup.findServer(into);
        assertNotNull(server);
        assertArrayEquals("#!elf".getBytes(), Files.readAllBytes(server));
        assertArrayEquals("lib".getBytes(), Files.readAllBytes(into.resolve("llama-b1/libllama.so")));
        if (!System.getProperty("os.name").toLowerCase().contains("win")) assertTrue(Files.isExecutable(server));
    }

    @Test
    void refusesToUnpackOutsideTheFolder() {
        Path into = Path.of("/tmp/somewhere");
        assertThrows(IOException.class, () -> Archives.inside(into, "../../etc/passwd"));
    }

    /** One tar entry, ustar format. */
    private static void tarEntry(ByteArrayOutputStream out, String name, char type, int mode, byte[] data, String link) throws IOException {
        byte[] header = new byte[512];
        put(header, 0, name, 100);
        put(header, 100, String.format("%07o", mode), 8);
        put(header, 108, "0000000", 8);
        put(header, 116, "0000000", 8);
        put(header, 124, String.format("%011o", data.length), 12);
        put(header, 136, "00000000000", 12);
        for (int i = 148; i < 156; i++) header[i] = ' ';
        header[156] = (byte) type;
        put(header, 157, link, 100);
        put(header, 257, "ustar", 6);
        put(header, 263, "00", 2);
        int sum = 0;
        for (byte b : header) sum += b & 0xff;
        put(header, 148, String.format("%06o", sum), 7);
        out.write(header);
        out.write(data);
        int pad = (512 - data.length % 512) % 512;
        out.write(new byte[pad]);
    }

    private static void put(byte[] header, int at, String text, int length) {
        byte[] bytes = text.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(bytes, 0, header, at, Math.min(bytes.length, length));
    }

    // ---- Picking a build ---------------------------------------------------------

    private static final String RELEASE = """
            {"tag_name":"b7388","assets":[
              {"name":"llama-b7388-bin-macos-arm64.tar.gz","size":10,"browser_download_url":"https://x/mac.tgz","digest":"sha256:aa"},
              {"name":"llama-b7388-bin-ubuntu-x64.tar.gz","size":11,"browser_download_url":"https://x/u.tgz"},
              {"name":"llama-b7388-bin-ubuntu-vulkan-x64.tar.gz","size":12,"browser_download_url":"https://x/uv.tgz"},
              {"name":"llama-b7388-bin-win-cpu-x64.zip","size":13,"browser_download_url":"https://x/wc.zip"},
              {"name":"llama-b7388-bin-win-vulkan-x64.zip","size":14,"browser_download_url":"https://x/wv.zip","digest":"sha256:bb"},
              {"name":"llama-b7388-bin-win-cuda-12.4-x64.zip","size":15,"browser_download_url":"https://x/cuda.zip"}]}""";

    @Test
    void picksTheBuildForThisSystem() {
        Object release = Json.parse(RELEASE);
        Catalog.Asset windows = Catalog.chooseRuntime(release, new Catalog.Platform("windows", "x64"), true);
        assertEquals("llama-b7388-bin-win-vulkan-x64.zip", windows.name());
        assertEquals("bb", windows.sha256());
        assertEquals("b7388", windows.release());
        assertEquals("llama-b7388-bin-win-cpu-x64.zip", Catalog.chooseRuntime(release, new Catalog.Platform("windows", "x64"), false).name());
        assertEquals("llama-b7388-bin-ubuntu-vulkan-x64.tar.gz", Catalog.chooseRuntime(release, new Catalog.Platform("linux", "x64"), true).name());
        assertEquals("llama-b7388-bin-macos-arm64.tar.gz", Catalog.chooseRuntime(release, new Catalog.Platform("macos", "arm64"), true).name());
        assertNull(Catalog.chooseRuntime(release, new Catalog.Platform("linux", "arm64"), true));
    }

    @Test
    void skipsReleasesWithNoBuildForThisSystem() {
        // llama.cpp's versioned releases (v0.7.0) carry no programs; the numbered builds do.
        Object releases = Json.parse("""
                [{"tag_name":"v0.7.0","assets":[{"name":"llama-v0.7.0-source.tar.gz","size":1,"browser_download_url":"https://x/s.tgz"}]},
                 {"tag_name":"b9999","draft":true,"assets":[{"name":"llama-b9999-bin-win-vulkan-x64.zip","size":1,"browser_download_url":"https://x/d.zip"}]},
                """ + RELEASE + "]");
        Catalog.Asset windows = Catalog.chooseRuntime(releases, new Catalog.Platform("windows", "x64"), true);
        assertEquals("llama-b7388-bin-win-vulkan-x64.zip", windows.name());
        assertEquals("b7388", windows.release());
        assertNull(Catalog.chooseRuntime(Json.parse("[]"), new Catalog.Platform("windows", "x64"), true));
    }

    @Test
    void readsTheModelsSizeAndChecksumFromTheListing() {
        Object listing = Json.parse("[{\"type\":\"file\",\"path\":\"gemma-3-4b-it-Q4_K_M.gguf\",\"size\":2489,\"lfs\":{\"oid\":\"abc\",\"size\":2489757}}]");
        assertEquals(2489757L, Catalog.sizeIn(listing, "gemma-3-4b-it-Q4_K_M.gguf")[0]);
        assertEquals("abc", Catalog.sha256In(listing, "gemma-3-4b-it-Q4_K_M.gguf"));
    }

    // ---- The server's command ------------------------------------------------------

    @Test
    void theServerOnlyListensOnThisComputer() {
        LocalServer server = new LocalServer(Path.of("llama-server"), Path.of("model.gguf"), Path.of("server.log"));
        List<String> command = server.command(8123, true);
        assertEquals("127.0.0.1", command.get(command.indexOf("--host") + 1));
        assertEquals("all", command.get(command.indexOf("-ngl") + 1));
        assertEquals("0", server.command(8123, false).get(command.indexOf("-ngl") + 1));
        assertTrue(command.contains("--no-webui"));
    }

    @Test
    void settingsAreKept() throws IOException {
        AiHome home = new AiHome(Files.createTempDirectory("ai"));
        assertEquals(AiHome.Backend.LOCAL, home.settings().backend());
        home.save(AiHome.Settings.defaults().withBackend(AiHome.Backend.OLLAMA).withGpu(false));
        assertEquals(AiHome.Backend.OLLAMA, home.settings().backend());
        assertFalse(home.settings().useGpu());
        assertTrue(Files.exists(home.folder().resolve("README.txt")));
    }
}
