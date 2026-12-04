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

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * What PoetWrite downloads to run AI on this computer, and from where.
 *
 * <b>The model:</b> Gemma 3 4B, Google's instruction-tuned model, in the
 * GGUF format llama.cpp reads, quantized to about 4.5 bits a weight
 * (Q4_K_M): 2.5 GB, about 4 GB of memory while running. From the
 * llama.cpp team's own repository on Hugging Face, which isn't gated: no
 * account needed. Its SHA-256 is checked after downloading; Hugging Face's
 * listing gives it, and the one below is the fallback.
 *
 * <b>The runtime:</b> llama.cpp's server, the newest GitHub release that has
 * a build for this system: Vulkan (most graphics cards) on Windows and
 * Linux, Metal on Apple silicon, or plain CPU. GitHub's listing gives each
 * file's SHA-256, checked the same way.
 */
public final class Catalog {
    private Catalog() {}

    /**
     * A model to download.
     *
     * @param repo       Hugging Face repository
     * @param file       file in it
     * @param bytes      its size, about, for before the listing's been read
     * @param sha256     its SHA-256, as published, for if the listing can't be read
     * @param ollamaName the same model's name in Ollama
     */
    public record ModelSpec(String name, String detail, String repo, String file, long bytes, String sha256,
                            String license, String licenseUrl, String ollamaName) {

        public URI download() {
            return URI.create("https://huggingface.co/" + repo + "/resolve/main/" + file);
        }

        /** Hugging Face's listing of the repository's files, with sizes and SHA-256s. */
        public URI listing() {
            return URI.create("https://huggingface.co/api/models/" + repo + "/tree/main");
        }

        public URI page() {
            return URI.create("https://huggingface.co/" + repo);
        }
    }

    public static final ModelSpec GEMMA_3_4B = new ModelSpec(
            "Gemma 3 4B",
            "Google's 4-billion-parameter instruction-tuned model, quantized to Q4_K_M",
            "ggml-org/gemma-3-4b-it-GGUF",
            "gemma-3-4b-it-Q4_K_M.gguf",
            2_490_000_000L,
            "882e8d2db44dc554fb0ea5077cb7e4bc49e7342a1f0da57901c0802ea21a0863",
            "Gemma Terms of Use",
            "https://ai.google.dev/gemma/terms",
            "gemma3:4b");

    /**
     * llama.cpp's recent releases, newest first, from GitHub's API. Not
     * {@code releases/latest}: since llama.cpp started versioned releases
     * (v0.7.0), "latest" points at one with no programs in it, and the
     * builds for each system are in the numbered ones (b11669, ...).
     */
    public static final URI RUNTIME_RELEASES = URI.create("https://api.github.com/repos/ggml-org/llama.cpp/releases?per_page=15");
    public static final URI RUNTIME_PAGE = URI.create("https://github.com/ggml-org/llama.cpp");
    public static final String RUNTIME_LICENSE = "MIT License";

    /** One file of a llama.cpp release. */
    public record Asset(String release, String name, URI url, long bytes, String sha256) {}

    /** The system PoetWrite runs on. */
    public record Platform(String os, String arch) {
        public static Platform current() {
            String name = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            String os = name.contains("win") ? "windows" : name.contains("mac") ? "macos" : "linux";
            String a = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
            String arch = a.contains("aarch64") || a.contains("arm64") ? "arm64" : "x64";
            return new Platform(os, arch);
        }

        public String label() {
            return switch (os) {
                case "windows" -> "Windows";
                case "macos" -> "macOS";
                default -> "Linux";
            } + " " + arch;
        }
    }

    /**
     * The release files that would run here, best first: with the graphics
     * card when asked and there's a build for it, then plain CPU.
     */
    static List<Pattern> runtimePatterns(Platform platform, boolean gpu) {
        String ext = "\\.(zip|tar\\.gz)$";
        List<String> names = new ArrayList<>();
        switch (platform.os()) {
            case "windows" -> {
                if (gpu && platform.arch().equals("x64")) names.add("bin-win-vulkan-x64");
                names.add("bin-win-cpu-" + platform.arch());
            }
            case "macos" -> names.add("bin-macos-" + platform.arch());
            default -> {
                if (gpu) names.add("bin-ubuntu-vulkan-" + platform.arch());
                names.add("bin-ubuntu-" + platform.arch());
            }
        }
        List<Pattern> patterns = new ArrayList<>();
        for (String n : names) patterns.add(Pattern.compile("^llama-b\\d+-" + Pattern.quote(n) + ext));
        return patterns;
    }

    /**
     * From GitHub's listing of releases, newest first (or a single release),
     * the file to download for this system: from the newest release that has
     * one, or null if none do.
     */
    public static Asset chooseRuntime(Object releases, Platform platform, boolean gpu) {
        List<?> list = releases instanceof List<?> l ? l : List.of(releases == null ? List.of() : releases);
        for (Pattern pattern : runtimePatterns(platform, gpu)) {
            for (Object release : list) {
                if (Json.get(release, "draft") instanceof Boolean draft && draft) continue;
                Asset asset = assetIn(release, pattern);
                if (asset != null) return asset;
            }
        }
        return null;
    }

    private static Asset assetIn(Object release, Pattern pattern) {
        String tag = Json.string(release, "tag_name");
        if (!(Json.get(release, "assets") instanceof List<?> assets)) return null;
        for (Object asset : assets) {
            String name = Json.string(asset, "name");
            String url = Json.string(asset, "browser_download_url");
            if (name == null || url == null || !pattern.matcher(name).find()) continue;
            String digest = Json.string(asset, "digest");
            String sha = digest != null && digest.startsWith("sha256:") ? digest.substring(7) : null;
            return new Asset(tag, name, URI.create(url), (long) Json.number(asset, 0, "size"), sha);
        }
        return null;
    }

    /** From Hugging Face's listing, the model file's size and SHA-256, or null. */
    public static long[] sizeIn(Object listing, String file) {
        if (!(listing instanceof List<?> files)) return null;
        for (Object f : files) {
            if (file.equals(Json.string(f, "path"))) {
                double size = Json.number(f, Json.number(f, -1, "size"), "lfs", "size");
                return size < 0 ? null : new long[]{(long) size};
            }
        }
        return null;
    }

    public static String sha256In(Object listing, String file) {
        if (!(listing instanceof List<?> files)) return null;
        for (Object f : files) {
            if (file.equals(Json.string(f, "path"))) {
                String oid = Json.string(f, "lfs", "oid");
                if (oid == null) oid = Json.string(f, "lfs", "sha256");
                return oid;
            }
        }
        return null;
    }
}
