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

import net.cdahmedeh.poetwrite.analysis.PoemAnalysis;
import net.cdahmedeh.poetwrite.analysis.PoemAnalyzer;
import net.cdahmedeh.poetwrite.poem.PoemParser;

import javax.swing.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Runs poem analysis on the {@link Worker} and hands the result to the UI.
 *
 * The flow, all of it:
 * <ol>
 *   <li>On start-up, the pronunciation data loads in the background (about
 *       half a second), then the first analysis runs, then the dictionary
 *       and tagger load and the poem is analysed again, now with parts of
 *       speech and meanings. The window is usable throughout.</li>
 *   <li>Each edit restarts a short timer. When typing pauses, the editor's
 *       text is taken on the UI thread and analysed on the worker.</li>
 *   <li>The result goes back to the UI thread, unless a newer request has
 *       been made since, in which case it's dropped.</li>
 * </ol>
 *
 * See decision 4 in docs/decisions.md.
 */
final class AnalysisRunner {

    // How long typing has to pause before analysing.
    private static final int DEBOUNCE_MS = 120;

    private final Worker worker;
    private final Supplier<String> text;
    private final Consumer<PoemAnalysis> onResult;
    private final Timer debounce;

    // Only touched on the UI thread.
    private long latestRequest;
    private PoemAnalysis latest = PoemAnalysis.EMPTY;

    /**
     * @param text     supplies the editor's text; called on the UI thread
     * @param onResult receives each analysis; called on the UI thread
     */
    AnalysisRunner(Worker worker, Supplier<String> text, Consumer<PoemAnalysis> onResult) {
        this.worker = worker;
        this.text = text;
        this.onResult = onResult;
        this.debounce = new Timer(DEBOUNCE_MS, e -> analyseNow());
        this.debounce.setRepeats(false);
    }

    /** Loads the data in the background, analysing as soon as it can. */
    void start() {
        worker.loadPronunciation();
        analyseNow();
        worker.loadDictionary(this::analyseNow);
    }

    /** Call on every edit. */
    void textChanged() {
        debounce.restart();
    }

    /** The most recent analysis delivered. Call on the UI thread. */
    PoemAnalysis latest() {
        return latest;
    }

    private void analyseNow() {
        String snapshot = text.get();
        long request = ++latestRequest;
        worker.run(
                tools -> PoemAnalyzer.analyze(PoemParser.parse(snapshot),
                        tools.pronouncer(), tools.tagger(), tools.lexicon(), tools.spelling()),
                analysis -> {
                    if (request != latestRequest) return;
                    latest = analysis;
                    onResult.accept(analysis);
                });
    }
}
