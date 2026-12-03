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

package net.cdahmedeh.poetwrite.ui;

import net.cdahmedeh.poetwrite.grammar.PartOfSpeechTagger;
import net.cdahmedeh.poetwrite.lexicon.Lexicon;
import net.cdahmedeh.poetwrite.pronunciation.Pronouncer;

import javax.swing.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The one background thread. Everything slow runs here, one task at a
 * time, in the order asked: loading the pronunciation data, the dictionary
 * and the part-of-speech tagger, analysing the poem, and the autocomplete's
 * searches.
 *
 * Tasks get the loaded data as {@link Tools} and hand their result back to
 * the UI thread. Because there's one thread, the data needs no locking,
 * and loading always finishes before the tasks queued after it.
 */
final class Worker {

    /**
     * What tasks get to work with. Any can be null: before it has loaded,
     * or if loading failed.
     */
    record Tools(Pronouncer pronouncer, Lexicon lexicon, PartOfSpeechTagger tagger) {}

    private final ExecutorService thread = Executors.newSingleThreadExecutor(runnable -> {
        Thread t = new Thread(runnable, "PoetWrite worker");
        t.setDaemon(true);
        return t;
    });

    // Only touched on the worker thread.
    private Pronouncer pronouncer;
    private Lexicon lexicon;
    private PartOfSpeechTagger tagger;

    /** Loads the pronunciation data, the dictionary right after. */
    void loadPronunciation() {
        thread.execute(() -> {
            try {
                pronouncer = Pronouncer.load();
            } catch (Exception | OutOfMemoryError e) {
                failed("pronunciation data; syllables and rhymes are off", e);
            }
        });
    }

    /**
     * Loads the dictionary and the part-of-speech tagger (RiTa). Queued
     * separately, so the first analysis can run between the loads and the
     * gutter fills in sooner.
     *
     * @param onLoaded runs on the UI thread afterwards, loaded or not
     */
    void loadDictionary(Runnable onLoaded) {
        thread.execute(() -> {
            try {
                lexicon = Lexicon.load();
            } catch (Exception | OutOfMemoryError e) {
                failed("dictionary; autocomplete and meanings are off", e);
            }
            try {
                tagger = PartOfSpeechTagger.rita();
            } catch (Exception | LinkageError e) {
                failed("part-of-speech tagger (RiTa); parts of speech are off", e);
            }
            SwingUtilities.invokeLater(onLoaded);
        });
    }

    /**
     * Runs a task in the background, then hands its result to the UI thread.
     *
     * @param task     runs on the worker thread
     * @param onResult runs on the UI thread
     */
    <T> void run(Function<Tools, T> task, Consumer<T> onResult) {
        thread.execute(() -> {
            T result = task.apply(new Tools(pronouncer, lexicon, tagger));
            SwingUtilities.invokeLater(() -> onResult.accept(result));
        });
    }

    private static void failed(String what, Throwable e) {
        System.err.println("PoetWrite couldn't load its " + what + ".");
        e.printStackTrace();
    }
}
