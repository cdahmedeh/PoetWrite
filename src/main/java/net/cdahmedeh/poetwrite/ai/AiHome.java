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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Locale;
import java.util.Properties;
import java.util.stream.Stream;

/**
 * The folder where PoetWrite keeps its AI files, and its AI settings.
 * <pre>
 *   Windows  %LOCALAPPDATA%\PoetWrite\ai
 *   macOS    ~/Library/Application Support/PoetWrite/ai
 *   Linux    $XDG_DATA_HOME/poetwrite/ai, or ~/.local/share/poetwrite/ai
 *
 *   runtime/       llama.cpp, the program that runs the model
 *   models/        the model file (Gemma 3 4B, 2.5 GB)
 *   downloads/     partial downloads, resumed if interrupted
 *   installed.json what's installed, from where, with its checksum
 *   settings.properties
 *   server.log     everything llama.cpp printed
 *   README.txt     this, for anyone who finds the folder
 * </pre>
 * Nothing AI-related is kept anywhere else. Deleting the folder removes it
 * all; {@link #removeDownloads} does the same from the app.
 */
public final class AiHome {

    /** Where the model runs. */
    public enum Backend {
        /** PoetWrite's own: llama.cpp and Gemma, downloaded into this folder. */
        LOCAL,
        /** Ollama, if it's installed and running on this computer. */
        OLLAMA,
        /** Any other server on this computer that speaks the OpenAI chat API (LM Studio...). */
        CUSTOM
    }

    /**
     * AI settings.
     *
     * @param useGpu      run the model on the graphics card when there is one
     * @param ollamaModel the model to use with Ollama
     * @param customUrl   another server's address, "http://127.0.0.1:1234"
     */
    public record Settings(Backend backend, boolean useGpu, String ollamaModel, String customUrl, String customModel) {
        public static Settings defaults() {
            return new Settings(Backend.LOCAL, true, Catalog.GEMMA_3_4B.ollamaName(), "http://127.0.0.1:1234", "");
        }

        public Settings withBackend(Backend b) { return new Settings(b, useGpu, ollamaModel, customUrl, customModel); }
        public Settings withGpu(boolean g) { return new Settings(backend, g, ollamaModel, customUrl, customModel); }
        public Settings withOllamaModel(String m) { return new Settings(backend, useGpu, m, customUrl, customModel); }
        public Settings withCustom(String url, String model) { return new Settings(backend, useGpu, ollamaModel, url, model); }
    }

    private final Path folder;

    public AiHome(Path folder) {
        this.folder = folder;
    }

    /** The usual folder for this system. */
    public static AiHome standard() {
        return new AiHome(defaultFolder());
    }

    static Path defaultFolder() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String home = System.getProperty("user.home");
        if (os.contains("win")) {
            String local = System.getenv("LOCALAPPDATA");
            return Path.of(local != null ? local : home, "PoetWrite", "ai");
        }
        if (os.contains("mac")) return Path.of(home, "Library", "Application Support", "PoetWrite", "ai");
        String xdg = System.getenv("XDG_DATA_HOME");
        return xdg != null && !xdg.isBlank() ? Path.of(xdg, "poetwrite", "ai") : Path.of(home, ".local", "share", "poetwrite", "ai");
    }

    public Path folder() { return folder; }
    public Path runtimeFolder() { return folder.resolve("runtime"); }
    public Path modelsFolder() { return folder.resolve("models"); }
    public Path downloadsFolder() { return folder.resolve("downloads"); }
    public Path manifest() { return folder.resolve("installed.json"); }
    public Path logFile() { return folder.resolve("server.log"); }
    private Path settingsFile() { return folder.resolve("settings.properties"); }

    /** The settings, or the defaults if none are saved. */
    public Settings settings() {
        Settings d = Settings.defaults();
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(settingsFile())) {
            p.load(in);
        } catch (IOException e) {
            return d;
        }
        Backend backend;
        try {
            backend = Backend.valueOf(p.getProperty("backend", d.backend().name()));
        } catch (IllegalArgumentException e) {
            backend = d.backend();
        }
        return new Settings(backend, Boolean.parseBoolean(p.getProperty("useGpu", String.valueOf(d.useGpu()))),
                p.getProperty("ollamaModel", d.ollamaModel()), p.getProperty("customUrl", d.customUrl()),
                p.getProperty("customModel", d.customModel()));
    }

    public void save(Settings settings) throws IOException {
        Files.createDirectories(folder);
        Properties p = new Properties();
        p.setProperty("backend", settings.backend().name());
        p.setProperty("useGpu", String.valueOf(settings.useGpu()));
        p.setProperty("ollamaModel", settings.ollamaModel());
        p.setProperty("customUrl", settings.customUrl());
        p.setProperty("customModel", settings.customModel());
        try (OutputStream out = Files.newOutputStream(settingsFile())) {
            p.store(out, "PoetWrite AI settings");
        }
        writeReadme();
    }

    /** A note in the folder saying what it is, for anyone who comes across it. */
    public void writeReadme() throws IOException {
        Files.createDirectories(folder);
        String text = """
                PoetWrite's AI files
                ====================

                PoetWrite put these here when you set up its AI features. They're only used
                by PoetWrite, and only on this computer.

                runtime/              llama.cpp (github.com/ggml-org/llama.cpp, MIT license),
                                      the program that runs the model
                models/               the model, Gemma 3 4B (Google, Gemma Terms of Use,
                                      ai.google.dev/gemma/terms), from
                                      huggingface.co/ggml-org/gemma-3-4b-it-GGUF
                downloads/            partial downloads
                installed.json        what was downloaded, from where, and its SHA-256
                settings.properties   your AI settings
                server.log            what llama.cpp printed while running

                PoetWrite starts llama.cpp only when you use an AI feature, listening on
                127.0.0.1 (this computer only), and stops it when PoetWrite closes. Your
                poems aren't sent anywhere.

                To remove everything, use "Remove AI files" in PoetWrite's Preferences (AI), or
                delete this folder.
                """;
        Files.writeString(folder.resolve("README.txt"), text, StandardCharsets.UTF_8);
    }

    /** How much the folder takes on disk. */
    public long sizeOnDisk() {
        if (!Files.isDirectory(folder)) return 0;
        try (Stream<Path> files = Files.walk(folder)) {
            return files.filter(Files::isRegularFile).mapToLong(p -> {
                try {
                    return Files.size(p);
                } catch (IOException e) {
                    return 0;
                }
            }).sum();
        } catch (IOException e) {
            return 0;
        }
    }

    /** Deletes the downloaded runtime and model, and partial downloads. Keeps the settings. */
    public void removeDownloads() throws IOException {
        for (Path p : new Path[]{runtimeFolder(), modelsFolder(), downloadsFolder(), manifest(), logFile()}) deleteTree(p);
    }

    static void deleteTree(Path path) throws IOException {
        if (!Files.exists(path)) return;
        try (Stream<Path> walk = Files.walk(path)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        }
    }
}
