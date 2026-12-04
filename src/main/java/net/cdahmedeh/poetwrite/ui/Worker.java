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

import net.cdahmedeh.poetwrite.generate.WordBank;
import net.cdahmedeh.poetwrite.grammar.Inflections;
import net.cdahmedeh.poetwrite.grammar.PartOfSpeechTagger;
import net.cdahmedeh.poetwrite.lexicon.Lexicon;
import net.cdahmedeh.poetwrite.pronunciation.Pronouncer;
import net.cdahmedeh.poetwrite.spelling.SpellChecker;

import javax.swing.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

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
    record Tools(Pronouncer pronouncer, Lexicon lexicon, PartOfSpeechTagger tagger, SpellChecker spelling,
                 Supplier<WordBanks> words) {}

    /**
     * The generators' words: RiTa's dictionary and the evocative register.
     * Either may be null if RiTa couldn't load.
     */
    record WordBanks(WordBank all, WordBank evocative) {}


    private final ExecutorService thread = Executors.newSingleThreadExecutor(runnable -> {
        Thread t = new Thread(runnable, "PoetWrite worker");
        t.setDaemon(true);
        return t;
    });

    // Only touched on the worker thread.
    private Pronouncer pronouncer;
    private Lexicon lexicon;
    private PartOfSpeechTagger tagger;
    private SpellChecker spelling;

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
     * Loads the dictionary, the spelling word list and the part-of-speech
     * tagger (RiTa). Queued separately, so the first analysis can run
     * between the loads and the gutter fills in sooner.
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
                spelling = SpellChecker.load();
            } catch (Exception | OutOfMemoryError e) {
                failed("spelling word list; spell checking is off", e);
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
            T result = task.apply(new Tools(pronouncer, lexicon, tagger, spelling, this::wordBanks));
            SwingUtilities.invokeLater(() -> onResult.accept(result));
        });
    }

    private static void failed(String what, Throwable e) {
        System.err.println("PoetWrite couldn't load its " + what + ".");
        e.printStackTrace();
    }

    private WordBanks wordBanks;

    /**
     * The word banks, built the first time a generator asks: about a second,
     * so not at startup. Runs on the worker thread, from a task's tools.
     */
    private WordBanks wordBanks() {
        if (wordBanks == null) {
            WordBank all = null, evocative = null;
            if (pronouncer != null && tagger != null) {
                WordBank.Inflector inflector = new WordBank.Inflector() {
                    @Override public String plural(String noun) { return Inflections.plural(noun); }
                    @Override public String thirdPerson(String verb) { return Inflections.thirdPerson(verb); }
                    @Override public String past(String verb) { return Inflections.past(verb); }
                    @Override public String gerund(String verb) { return Inflections.gerund(verb); }
                };
                try {
                    all = WordBank.build(Inflections::forEachDictionaryWord, inflector, pronouncer, lexicon);
                    evocative = WordBank.evocative(inflector, pronouncer, lexicon);
                } catch (Exception | LinkageError e) {
                    failed("word banks; generative writing is off", e);
                }
            }
            // Not kept until RiTa has loaded, so a later ask tries again.
            if (all == null && tagger == null) return new WordBanks(null, null);
            wordBanks = new WordBanks(all, evocative);
        }
        return wordBanks;
    }
}
