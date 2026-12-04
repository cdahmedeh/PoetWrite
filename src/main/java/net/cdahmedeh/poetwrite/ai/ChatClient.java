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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Talks to a model server on this computer the way most of them speak,
 * the OpenAI chat API: {@code POST /v1/chat/completions} with {@code
 * "stream": true}, the reply coming back a piece at a time as server-sent
 * events ({@code data: {...}} lines, then {@code data: [DONE]}).
 *
 * llama.cpp's server, Ollama and LM Studio all speak it, so PoetWrite's own
 * server and one already running on the computer work the same way.
 * {@code cache_prompt} asks llama.cpp to reuse the work done on a prompt
 * that starts like the last one (the poem), which makes a second
 * suggestion much quicker; other servers ignore it.
 */
public final class ChatClient implements Chat {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration CHECK_TIMEOUT = Duration.ofSeconds(3);

    private final URI base;
    private final String model;
    private final HttpClient http;
    private volatile double tokensPerSecond;

    /**
     * @param base  the server, "http://127.0.0.1:8080"
     * @param model the model's name, for servers that host several (Ollama:
     *              "gemma3:4b"); llama.cpp's ignores it
     */
    public ChatClient(URI base, String model) {
        this.base = base;
        this.model = model;
        this.http = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).version(HttpClient.Version.HTTP_1_1).build();
    }

    public URI base() {
        return base;
    }

    /** How fast the last reply came, in tokens a second, or 0 before any. */
    public double tokensPerSecond() {
        return tokensPerSecond;
    }

    /** Whether the server answers and has its model loaded: llama.cpp's /health, or the model list. */
    public boolean ready() {
        for (String path : List.of("/health", "/v1/models")) {
            try {
                HttpRequest request = HttpRequest.newBuilder(base.resolve(path)).timeout(CHECK_TIMEOUT).GET().build();
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200) return true;
                if (response.statusCode() == 503) return false;     // llama.cpp: still loading
            } catch (IOException e) {
                return false;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    /** The model names the server offers, or empty if it can't be reached. */
    public List<String> models() {
        List<String> names = new ArrayList<>();
        try {
            HttpRequest request = HttpRequest.newBuilder(base.resolve("/v1/models")).timeout(CHECK_TIMEOUT).GET().build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) return names;
            if (Json.get(Json.parse(response.body()), "data") instanceof List<?> data) {
                for (Object item : data) {
                    String id = Json.string(item, "id");
                    if (id != null) names.add(id);
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            // Nothing there.
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return names;
    }

    @Override
    public String reply(List<Message> messages, Options options, Consumer<String> onText, BooleanSupplier cancelled)
            throws IOException {
        HttpRequest request = HttpRequest.newBuilder(base.resolve("/v1/chat/completions"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(Json.write(body(messages, options)), StandardCharsets.UTF_8))
                .build();
        HttpResponse<InputStream> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (ConnectException e) {
            throw new IOException("The model isn't running at " + base + ".", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", e);
        }
        if (response.statusCode() != 200) {
            String error;
            try (InputStream in = response.body()) {
                error = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            String message = Json.string(safeParse(error), "error", "message");
            throw new IOException("The model's server said " + response.statusCode() + ": "
                    + (message != null ? message : error.strip()));
        }

        StringBuilder text = new StringBuilder();
        long started = System.nanoTime();
        int pieces = 0;
        try (InputStream in = response.body();
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (cancelled.getAsBoolean()) break;
                if (!line.startsWith("data:")) continue;
                String data = line.substring(5).strip();
                if (data.equals("[DONE]")) break;
                Object event = safeParse(data);
                String error = Json.string(event, "error", "message");
                if (error != null) throw new IOException("The model's server said: " + error);
                String piece = Json.string(event, "choices", 0, "delta", "content");
                if (piece == null || piece.isEmpty()) continue;
                text.append(piece);
                pieces++;
                onText.accept(piece);
            }
        }
        double seconds = (System.nanoTime() - started) / 1e9;
        if (pieces > 4 && seconds > 0) tokensPerSecond = pieces / seconds;
        return text.toString();
    }

    private Map<String, Object> body(List<Message> messages, Options options) {
        Map<String, Object> body = new LinkedHashMap<>();
        if (model != null) body.put("model", model);
        List<Object> list = new ArrayList<>();
        for (Message m : messages) {
            Map<String, Object> message = new LinkedHashMap<>();
            message.put("role", m.role());
            message.put("content", m.content());
            list.add(message);
        }
        body.put("messages", list);
        body.put("stream", true);
        body.put("temperature", options.temperature());
        body.put("top_p", options.topP());
        body.put("max_tokens", options.maxTokens());
        if (!options.stop().isEmpty()) body.put("stop", new ArrayList<Object>(options.stop()));
        body.put("cache_prompt", true);
        return body;
    }

    private static Object safeParse(String text) {
        try {
            return Json.parse(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
