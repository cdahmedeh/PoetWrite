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

import net.cdahmedeh.poetwrite.ai.Catalog.Asset;
import net.cdahmedeh.poetwrite.ai.Catalog.ModelSpec;
import net.cdahmedeh.poetwrite.ai.Catalog.Platform;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

/**
 * Sets up PoetWrite's own AI: downloads llama.cpp's server for this system
 * and the Gemma model into the {@link AiHome}, checks both against their
 * published SHA-256, unpacks the server, and records what's installed in
 * {@code installed.json}.
 *
 * Steps that are done already are skipped, and an interrupted download is
 * resumed, so running it again finishes what's missing.
 */
public final class Setup {

    /** Told what's happening. */
    public interface Listener {
        /** A new step: "Downloading Gemma 3 4B (2.5 GB)". */
        void step(String what);
        /** How far the current step is, in bytes; total 0 if unknown. */
        void progress(long done, long total);
    }

    /**
     * What's installed.
     *
     * @param server  the server program, or null
     * @param release its llama.cpp release, "b7388"
     * @param build   which build, "llama-b7388-bin-win-vulkan-x64.zip"
     * @param model   the model file, or null
     */
    public record Installed(Path server, String release, String build, Path model, String modelSha256) {
        public boolean ready() {
            return server != null && Files.isRegularFile(server) && model != null && Files.isRegularFile(model);
        }
    }

    private final AiHome home;
    private final ModelSpec model;
    private final Downloader downloader = new Downloader();

    public Setup(AiHome home, ModelSpec model) {
        this.home = home;
        this.model = model;
    }

    /** What's installed now, from the record and what's on disk. */
    public Installed installed() {
        Object manifest = null;
        try {
            if (Files.exists(home.manifest())) manifest = Json.parse(Files.readString(home.manifest()));
        } catch (IOException | IllegalArgumentException e) {
            // Missing or broken: look on disk.
        }
        Path server = findServer(home.runtimeFolder());
        Path modelFile = home.modelsFolder().resolve(model.file());
        return new Installed(server, Json.string(manifest, "runtime", "release"), Json.string(manifest, "runtime", "build"),
                Files.isRegularFile(modelFile) ? modelFile : null, Json.string(manifest, "model", "sha256"));
    }

    /**
     * Installs what's missing. Blocks for as long as the downloads take;
     * call off the UI thread.
     *
     * @return false if cancelled
     */
    public boolean install(boolean gpu, Listener listener, BooleanSupplier cancelled) throws IOException {
        home.writeReadme();
        Installed before = installed();
        Map<String, Object> manifest = new LinkedHashMap<>();

        // 1. llama.cpp
        if (before.server() == null) {
            listener.step("Finding llama.cpp's newest build for " + Platform.current().label());
            Object releases = Json.parse(downloader.text(Catalog.RUNTIME_RELEASES));
            Asset asset = Catalog.chooseRuntime(releases, Platform.current(), gpu);
            if (asset == null) throw new IOException("None of llama.cpp's recent releases has a build for "
                    + Platform.current().label() + ". See " + Catalog.RUNTIME_PAGE + "/releases.");
            Path archive = home.downloadsFolder().resolve(asset.name());
            listener.step("Downloading llama.cpp " + asset.release() + " (" + size(asset.bytes()) + ")");
            if (!downloader.download(asset.url(), archive, asset.bytes(), asset.sha256(), listener::progress, cancelled)) return false;
            listener.step("Unpacking llama.cpp");
            listener.progress(0, 0);
            Path into = home.runtimeFolder().resolve(asset.release());
            AiHome.deleteTree(into);
            Archives.extract(archive, into);
            Files.deleteIfExists(archive);
            if (findServer(home.runtimeFolder()) == null) throw new IOException("The llama.cpp download has no llama-server in it.");
            manifest.put("runtime", Map.of("release", asset.release(), "build", asset.name(), "from", asset.url().toString(),
                    "sha256", asset.sha256() == null ? "" : asset.sha256(), "installed", Instant.now().toString()));
        } else if (before.release() != null) {
            manifest.put("runtime", Map.of("release", before.release(), "build", before.build() == null ? "" : before.build()));
        }

        // 2. The model
        Path modelFile = home.modelsFolder().resolve(model.file());
        String sha = before.modelSha256();
        if (!Files.isRegularFile(modelFile)) {
            listener.step("Checking " + model.name() + " on Hugging Face");
            long bytes = model.bytes();
            sha = model.sha256();
            try {
                Object listing = Json.parse(downloader.text(model.listing()));
                long[] size = Catalog.sizeIn(listing, model.file());
                String published = Catalog.sha256In(listing, model.file());
                if (size != null) bytes = size[0];
                if (published != null) sha = published;
            } catch (IOException | IllegalArgumentException e) {
                // The listing's down: go by the known size and checksum.
            }
            listener.step("Downloading " + model.name() + " (" + size(bytes) + ")");
            Path partial = home.downloadsFolder().resolve(model.file());
            if (!downloader.download(model.download(), partial, bytes, null, listener::progress, cancelled)) return false;
            listener.step("Checking " + model.name() + "'s SHA-256");
            listener.progress(0, 0);
            String actual = Downloader.sha256(partial, cancelled);
            if (actual == null) return false;
            if (!actual.equalsIgnoreCase(sha)) {
                Files.deleteIfExists(partial);
                throw new IOException(model.file() + " didn't match its published SHA-256 and was deleted. Expected "
                        + sha + ", got " + actual + ".");
            }
            Files.createDirectories(home.modelsFolder());
            Files.move(partial, modelFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        manifest.put("model", Map.of("name", model.name(), "file", model.file(), "from", model.download().toString(),
                "sha256", sha == null ? "" : sha, "license", model.license() + " (" + model.licenseUrl() + ")"));
        Files.writeString(home.manifest(), Json.write(manifest), StandardCharsets.UTF_8);
        listener.step("Ready");
        return true;
    }

    /** The llama-server program under a folder, or null. */
    public static Path findServer(Path folder) {
        if (!Files.isDirectory(folder)) return null;
        try (Stream<Path> files = Files.walk(folder)) {
            return files.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().equals("llama-server")
                            || p.getFileName().toString().equals("llama-server.exe"))
                    .findFirst().orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    /** "2.5 GB", "48 MB". */
    public static String size(long bytes) {
        if (bytes <= 0) return "size unknown";
        if (bytes >= 1_000_000_000L) return String.format("%.1f GB", bytes / 1e9);
        if (bytes >= 1_000_000L) return String.format("%.0f MB", bytes / 1e6);
        return String.format("%.0f kB", bytes / 1e3);
    }
}
