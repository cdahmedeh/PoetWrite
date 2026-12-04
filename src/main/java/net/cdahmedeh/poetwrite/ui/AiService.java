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

import net.cdahmedeh.poetwrite.ai.AiHome;
import net.cdahmedeh.poetwrite.ai.AiHome.Backend;
import net.cdahmedeh.poetwrite.ai.AiHome.Settings;
import net.cdahmedeh.poetwrite.ai.Catalog;
import net.cdahmedeh.poetwrite.ai.ChatClient;
import net.cdahmedeh.poetwrite.ai.LocalServer;
import net.cdahmedeh.poetwrite.ai.Setup;

import javax.swing.*;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * PoetWrite's link to its AI: the settings, what's installed, the local
 * server, and a thread of its own for talking to the model. The model can
 * take half a minute to write a stanza, so it never runs on the worker
 * thread, which keeps the gutter and hovers up to date meanwhile.
 *
 * The server starts the first time an AI feature is used, not when
 * PoetWrite opens, and stops when PoetWrite closes or when asked.
 */
final class AiService {

    private static final URI OLLAMA = URI.create("http://127.0.0.1:11434");

    private final AiHome home = AiHome.standard();
    private final Setup setup = new Setup(home, Catalog.GEMMA_3_4B);
    private final ExecutorService thread = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "PoetWrite AI");
        t.setDaemon(true);
        return t;
    });
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    private volatile Settings settings = home.settings();
    private volatile LocalServer server;
    private volatile ChatClient client;
    private volatile String problem;
    // When loading the model started, or 0 when it isn't loading.
    private volatile long loadingSince;

    /**
     * Downloading and setting up, or how it last ended.
     *
     * @param running whether it's going now
     * @param step    what it's doing, or how it ended
     * @param done    bytes so far of the current download
     * @param total   its size, or 0 if not known
     * @param failed  whether it ended with an error, said in {@code step}
     */
    record Install(boolean running, String step, long done, long total, boolean failed) {
        static final Install IDLE = new Install(false, "", 0, 0, false);
    }

    private static final long INSTALL_UPDATE_MS = 250;

    private volatile Install install = Install.IDLE;
    private volatile AtomicBoolean installCancelled;
    private volatile long lastInstallUpdate;

    AiHome home() { return home; }
    Setup setup() { return setup; }
    Settings settings() { return settings; }

    void save(Settings newSettings) {
        boolean restart = newSettings.backend() != settings.backend() || newSettings.useGpu() != settings.useGpu();
        settings = newSettings;
        try {
            home.save(newSettings);
        } catch (IOException e) {
            problem = e.getMessage();
        }
        if (restart) stop();
        changed();
    }

    /** Whether there's a model to use: set up, or another backend chosen. */
    boolean available() {
        return settings.backend() != Backend.LOCAL || setup.installed().ready();
    }

    /** The local server, while running. */
    LocalServer server() {
        LocalServer s = server;
        return s != null && s.running() ? s : null;
    }

    /** How fast the last reply came, in tokens a second, or 0. */
    double speed() {
        ChatClient c = client;
        return c == null ? 0 : c.tokensPerSecond();
    }

    /** What last went wrong, or null. */
    String problem() {
        return problem;
    }

    /** Whether the model is loaded and answering: ready to write. */
    boolean ready() {
        return client != null && (settings.backend() != Backend.LOCAL || server() != null);
    }

    /** Whether the model is being loaded (or another server checked) now. */
    boolean loading() {
        return loadingSince != 0;
    }

    /** How long it's been loading, in milliseconds. */
    long loadingMillis() {
        long since = loadingSince;
        return since == 0 ? 0 : System.currentTimeMillis() - since;
    }

    /** Starts loading the model, unless it's loaded, loading, or not set up. */
    void load() {
        if (!available() || ready() || loading()) return;
        loadingSince = System.currentTimeMillis();
        changed();
        start();
    }

    Install install() {
        return install;
    }

    /**
     * Downloads and sets up what's missing, on a thread of its own, so it
     * goes on with the preferences closed. Does nothing if already going.
     */
    void startInstall(boolean gpu) {
        if (install.running()) return;
        AtomicBoolean cancelled = new AtomicBoolean();
        installCancelled = cancelled;
        install = new Install(true, Strings.AI_PREPARING, 0, 0, false);
        changed();
        Thread worker = new Thread(() -> {
            try {
                boolean done = setup.install(gpu, new Setup.Listener() {
                    @Override public void step(String what) {
                        install = new Install(true, what, 0, 0, false);
                        changed();
                    }

                    @Override public void progress(long done, long total) {
                        Install now = install;
                        install = new Install(true, now.step(), done, total, false);
                        long time = System.currentTimeMillis();
                        if (time - lastInstallUpdate >= INSTALL_UPDATE_MS || (total > 0 && done >= total)) {
                            lastInstallUpdate = time;
                            changed();
                        }
                    }
                }, cancelled::get);
                install = new Install(false, done ? Strings.AI_DONE : Strings.AI_CANCELLED, 0, 0, false);
            } catch (IOException | RuntimeException e) {
                install = new Install(false, e.getMessage() == null ? e.toString() : e.getMessage(), 0, 0, true);
            }
            changed();
        }, "PoetWrite download");
        worker.setDaemon(true);
        worker.start();
    }

    /** Stops downloading; what's downloaded so far is kept, to carry on from. */
    void cancelInstall() {
        AtomicBoolean c = installCancelled;
        if (c != null) c.set(true);
    }

    /** Runs a task on the AI thread. */
    void run(Runnable task) {
        thread.execute(task);
    }

    /**
     * A client for the model, starting PoetWrite's own server first if
     * needed. Call on the AI thread: it can take a minute.
     *
     * @param status told what's happening while it starts
     */
    ChatClient client(Consumer<String> status, BooleanSupplier cancelled) throws IOException {
        Settings s = settings;
        switch (s.backend()) {
            case OLLAMA -> {
                if (client != null) return client;
                ChatClient c = new ChatClient(OLLAMA, s.ollamaModel());
                if (!loadingCheck(c)) throw problem("Ollama isn't running on this computer (" + OLLAMA + ").");
                return remember(c);
            }
            case CUSTOM -> {
                if (client != null) return client;
                ChatClient c = new ChatClient(URI.create(s.customUrl()), s.customModel().isBlank() ? null : s.customModel());
                if (!loadingCheck(c)) throw problem("Nothing answers at " + s.customUrl() + ".");
                return remember(c);
            }
            default -> {
                Setup.Installed installed = setup.installed();
                if (!installed.ready()) throw new IOException(Strings.AI_NOT_SET_UP);
                LocalServer running = server;
                if (running != null && running.running() && client != null) return client;
                status.accept(Strings.AI_STARTING);
                LocalServer fresh = new LocalServer(installed.server(), installed.model(), home.logFile());
                server = fresh;
                if (loadingSince == 0) loadingSince = System.currentTimeMillis();
                changed();
                try {
                    URI address = fresh.start(s.useGpu(), cancelled);
                    problem = null;
                    return remember(new ChatClient(address, null));
                } catch (IOException e) {
                    problem = e.getMessage();
                    server = null;
                    throw e;
                } finally {
                    loadingSince = 0;
                    changed();
                }
            }
        }
    }

    /** Whether another server answers, counting the check as loading. */
    private boolean loadingCheck(ChatClient c) {
        if (loadingSince == 0) loadingSince = System.currentTimeMillis();
        changed();
        try {
            return c.ready();
        } finally {
            loadingSince = 0;
            changed();
        }
    }

    private IOException problem(String message) {
        problem = message;
        changed();
        return new IOException(message);
    }

    private ChatClient remember(ChatClient c) {
        problem = null;
        client = c;
        changed();
        return c;
    }

    /** Starts PoetWrite's own server without waiting for a question. */
    void start() {
        run(() -> {
            try {
                client(status -> { }, () -> false);
            } catch (IOException e) {
                problem = e.getMessage();
            } finally {
                loadingSince = 0;
                changed();
            }
        });
    }

    /** Stops PoetWrite's own server, freeing its memory. */
    void stop() {
        loadingSince = 0;
        LocalServer s = server;
        server = null;
        client = null;
        if (s != null) s.stop();
        changed();
    }

    /** On closing PoetWrite. */
    void shutdown() {
        cancelInstall();
        stop();
        thread.shutdownNow();
    }

    /** Whether Ollama is running on this computer. Blocks briefly. */
    static boolean ollamaRunning() {
        return new ChatClient(OLLAMA, null).ready();
    }

    void addListener(Runnable listener) {
        listeners.add(listener);
    }

    void removeListener(Runnable listener) {
        listeners.remove(listener);
    }

    void changed() {
        SwingUtilities.invokeLater(() -> listeners.forEach(Runnable::run));
    }
}
