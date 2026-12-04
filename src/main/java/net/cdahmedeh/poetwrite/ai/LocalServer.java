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
import java.net.ServerSocket;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Runs llama.cpp's server with the model, on this computer only:
 * <pre>
 *   llama-server -m gemma-3-4b-it-Q4_K_M.gguf --host 127.0.0.1 --port (free port)
 *                -c 8192 -np 1 -ngl all|0 --no-webui -a gemma-3-4b
 * </pre>
 * 127.0.0.1 means nothing outside this computer can reach it. One slot
 * with 8,192 tokens of context holds a long poem and its instructions;
 * Gemma 3's sliding-window attention keeps that cheap (about 4 GB of
 * memory in all). "-ngl all" puts the
 * model on the graphics card when there is one; 0 keeps it on the CPU.
 * Everything it prints goes to {@code server.log}.
 */
public final class LocalServer {

    public static final int CONTEXT = 8192;
    private static final long STARTUP_LIMIT_MS = 180_000;

    private final Path server;
    private final Path model;
    private final Path log;
    private Process process;
    private URI address;

    public LocalServer(Path server, Path model, Path log) {
        this.server = server;
        this.model = model;
        this.log = log;
    }

    /** The command it runs, to show as is. */
    public List<String> command(int port, boolean gpu) {
        List<String> command = new ArrayList<>(List.of(
                server.toString(), "-m", model.toString(),
                "--host", "127.0.0.1", "--port", String.valueOf(port),
                "-c", String.valueOf(CONTEXT), "-np", "1",
                "-ngl", gpu ? "all" : "0",
                "--no-webui", "-a", "gemma-3-4b"));
        return command;
    }

    /**
     * Starts the server and waits until the model is loaded (a few seconds
     * to a minute). Blocks; call off the UI thread.
     *
     * @return the address to talk to it at
     */
    public synchronized URI start(boolean gpu, BooleanSupplier cancelled) throws IOException {
        if (running()) return address;
        int port = freePort();
        Files.createDirectories(log.getParent());
        ProcessBuilder builder = new ProcessBuilder(command(port, gpu))
                .directory(server.getParent().toFile())
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.to(log.toFile()));
        process = builder.start();
        address = URI.create("http://127.0.0.1:" + port);
        ChatClient client = new ChatClient(address, null);
        long deadline = System.currentTimeMillis() + STARTUP_LIMIT_MS;
        while (System.currentTimeMillis() < deadline) {
            if (cancelled.getAsBoolean()) {
                stop();
                throw new IOException("Cancelled");
            }
            if (!process.isAlive()) {
                String tail = tail(log, 12);
                process = null;
                throw new IOException("llama.cpp stopped while loading the model.\n\n" + tail);
            }
            if (client.ready()) return address;
            try {
                Thread.sleep(400);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                stop();
                throw new IOException("Interrupted", e);
            }
        }
        stop();
        throw new IOException("llama.cpp took more than three minutes to load the model. See server.log.");
    }

    public synchronized boolean running() {
        return process != null && process.isAlive();
    }

    public synchronized URI address() {
        return running() ? address : null;
    }

    /** The server's process id, while running, or -1. */
    public synchronized long pid() {
        return running() ? process.pid() : -1;
    }

    /** Stops the server, freeing its memory. */
    public synchronized void stop() {
        if (process == null) return;
        process.destroy();
        try {
            if (!process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) process.destroyForcibly();
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
        }
        process = null;
    }

    private static int freePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    /** The last lines of a file, to say why something failed. */
    public static String tail(Path file, int lines) {
        try {
            List<String> all = Files.readAllLines(file);
            return String.join("\n", all.subList(Math.max(0, all.size() - lines), all.size()));
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }
}
