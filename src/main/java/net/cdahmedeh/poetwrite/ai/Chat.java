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
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** A chat with a language model: the assistant's only link to one, so tests can stand in. */
public interface Chat {

    /** One message of a chat. */
    record Message(String role, String content) {
        public static Message user(String content) { return new Message("user", content); }
        public static Message assistant(String content) { return new Message("assistant", content); }
    }

    /**
     * How to sample.
     *
     * @param temperature how adventurous: 0 always takes the likeliest word, 1 and up wanders
     * @param maxTokens   at most this many tokens (about ¾ of a word each)
     * @param stop        text that ends the reply early, or empty
     */
    record Options(double temperature, double topP, int maxTokens, List<String> stop) {
        public static Options of(double temperature, int maxTokens) {
            return new Options(temperature, 0.95, maxTokens, List.of());
        }

        public Options stoppingAt(String... stop) {
            return new Options(temperature, topP, maxTokens, List.of(stop));
        }
    }

    /**
     * The model's reply to a chat, as it's written: {@code onText} gets each
     * new piece. Returns the whole reply, or what there was when {@code
     * cancelled} turned true. Blocks; call off the UI thread.
     */
    String reply(List<Message> messages, Options options, Consumer<String> onText, BooleanSupplier cancelled)
            throws IOException;
}
