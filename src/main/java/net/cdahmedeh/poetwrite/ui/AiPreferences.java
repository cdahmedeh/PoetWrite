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

import net.cdahmedeh.poetwrite.ai.AiHome.Backend;
import net.cdahmedeh.poetwrite.ai.AiHome.Settings;
import net.cdahmedeh.poetwrite.ai.Catalog;
import net.cdahmedeh.poetwrite.ai.LocalServer;
import net.cdahmedeh.poetwrite.ai.Setup;
import net.cdahmedeh.poetwrite.ui.PreferencesWindow.Group;
import net.cdahmedeh.poetwrite.ui.PreferencesWindow.PageContent;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

import static net.cdahmedeh.poetwrite.ui.PreferencesWindow.note;
import static net.cdahmedeh.poetwrite.ui.PreferencesWindow.row;
import static net.cdahmedeh.poetwrite.ui.PreferencesWindow.spread;
import static net.cdahmedeh.poetwrite.ui.PreferencesWindow.wrapping;

/**
 * The AI page of the preferences: everything about PoetWrite's AI, in
 * plain view.
 *
 * <ul>
 *   <li><b>Where the model runs:</b> PoetWrite's own llama.cpp and Gemma,
 *       Ollama, or another server; and the graphics card. Wait for OK or
 *       Apply.</li>
 *   <li><b>Gemma on this computer:</b> what's downloaded, from where, under
 *       which license; the download itself, step by step.</li>
 *   <li><b>Status:</b> whether the model is running, where, how fast.</li>
 *   <li><b>Files:</b> the folder it all lives in, its size, the log, and
 *       removing it all.</li>
 * </ul>
 *
 * The download runs in {@link AiService}, so it goes on with the window
 * closed, and shows again when it's opened.
 */
final class AiPreferences extends PreferencesWindow.Page {

    private final AiService ai;
    private final Runnable refresher = this::refresh;
    private PageContent content;

    private final JRadioButton local = new JRadioButton(Strings.AI_BACKEND_LOCAL);
    private final JRadioButton ollama = new JRadioButton(Strings.AI_BACKEND_OLLAMA);
    private final JRadioButton custom = new JRadioButton(Strings.AI_BACKEND_CUSTOM);
    private final JTextField ollamaModel = new JTextField(12);
    private final JTextField customUrl = new JTextField(18);
    private final JTextField customModel = new JTextField(10);
    private final JLabel ollamaModelLabel = new JLabel(Strings.AI_MODEL_FIELD);
    private final JLabel customUrlLabel = new JLabel(Strings.AI_ADDRESS_FIELD);
    private final JLabel customModelLabel = new JLabel(Strings.AI_MODEL_FIELD);
    private final JCheckBox gpu = new JCheckBox(Strings.AI_USE_GPU);

    private final JLabel runtimeRow = new JLabel();
    private final JLabel runtimeState = new JLabel();
    private final JLabel modelRow = new JLabel();
    private final JLabel modelState = new JLabel();
    private final JCheckBox license = new JCheckBox(Strings.AI_LICENSE);
    private final JButton download = new JButton(Strings.AI_DOWNLOAD);
    private final JButton cancel = new JButton(Strings.AI_CANCEL);
    private final JProgressBar progress = new JProgressBar(0, 1000);
    private final JTextArea step = wrapping(" ");
    private Group downloads;

    private final JTextArea status = wrapping(" ");
    private final JButton start = new JButton(Strings.AI_START);
    private final JButton stop = new JButton(Strings.AI_STOP);
    private final JTextArea folder = wrapping(" ");

    AiPreferences(AiService ai) {
        this.ai = ai;
    }

    @Override
    String title() {
        return Strings.PREFS_AI;
    }

    @Override
    Icon icon() {
        return Icons.aiLarge();
    }

    @Override
    JComponent content() {
        if (content != null) return content;
        content = new PageContent();
        content.section(note(Strings.AI_PRIVATE_NOTE));

        // Where the model runs
        ButtonGroup group = new ButtonGroup();
        for (JRadioButton b : new JRadioButton[]{local, ollama, custom}) {
            group.add(b);
            b.addActionListener(e -> edited());
        }
        for (JTextField f : new JTextField[]{ollamaModel, customUrl, customModel}) {
            f.setMaximumSize(f.getPreferredSize());
            f.getDocument().addDocumentListener(new DocumentListener() {
                @Override public void insertUpdate(DocumentEvent e) { edited(); }
                @Override public void removeUpdate(DocumentEvent e) { edited(); }
                @Override public void changedUpdate(DocumentEvent e) { edited(); }
            });
        }
        gpu.addActionListener(e -> edited());
        content.section(new Group(Strings.AI_WHERE)
                .add(row(local))
                .add(row(ollama))
                .indented(row(ollamaModelLabel, ollamaModel))
                .add(row(custom))
                .indented(row(customUrlLabel, customUrl, Box.createHorizontalStrut(6), customModelLabel, customModel))
                .gap()
                .add(row(gpu))
                .indented(note(Strings.AI_USE_GPU_NOTE)));

        // Gemma on this computer
        JButton read = linkButton(Strings.AI_READ_LICENSE, URI.create(Catalog.GEMMA_3_4B.licenseUrl()));
        license.addActionListener(e -> refresh());
        download.addActionListener(e -> {
            applyIfPending();
            ai.startInstall(gpu.isSelected());
        });
        cancel.addActionListener(e -> ai.cancelInstall());
        progress.setStringPainted(true);
        progress.setString("");
        downloads = new Group(Strings.AI_DOWNLOADS)
                .add(spread(runtimeRow, runtimeState))
                .add(spread(modelRow, modelState))
                .add(row(license, read))
                .add(row(download, cancel))
                .gap()
                .add(progress)
                .add(step)
                .gap()
                .add(note(Strings.AI_HOW_NOTE));
        content.section(downloads);

        // Status
        start.addActionListener(e -> {
            applyIfPending();
            ai.start();
        });
        stop.addActionListener(e -> ai.stop());
        content.section(new Group(Strings.AI_STATUS)
                .add(status)
                .add(row(start, stop)));

        // Files
        JButton openFolder = new JButton(Strings.AI_OPEN_FOLDER);
        openFolder.addActionListener(e -> openFile(ai.home().folder()));
        JButton log = new JButton(Strings.AI_SHOW_LOG);
        log.addActionListener(e -> openFile(ai.home().logFile()));
        JButton remove = new JButton(Strings.AI_REMOVE);
        remove.addActionListener(e -> remove());
        content.section(new Group(Strings.AI_FOLDER)
                .add(folder)
                .add(row(openFolder, log, remove)));

        load(ai.settings());
        ai.addListener(refresher);
        refresh();
        return content;
    }

    // -------------------------------------------------------------------------
    // Settings: wait for OK or Apply

    private void load(Settings s) {
        local.setSelected(s.backend() == Backend.LOCAL);
        ollama.setSelected(s.backend() == Backend.OLLAMA);
        custom.setSelected(s.backend() == Backend.CUSTOM);
        ollamaModel.setText(s.ollamaModel());
        customUrl.setText(s.customUrl());
        customModel.setText(s.customModel());
        gpu.setSelected(s.useGpu());
    }

    /** The settings as they stand on the page. */
    private Settings onPage() {
        Backend backend = ollama.isSelected() ? Backend.OLLAMA : custom.isSelected() ? Backend.CUSTOM : Backend.LOCAL;
        return new Settings(backend, gpu.isSelected(), ollamaModel.getText().strip(), customUrl.getText().strip(),
                customModel.getText().strip());
    }

    @Override
    boolean pending() {
        return content != null && !onPage().equals(ai.settings());
    }

    @Override
    void apply() {
        ai.save(onPage());
    }

    @Override
    void closed() {
        ai.removeListener(refresher);
    }

    /** Download and Start use what's on the page, so it's saved first. */
    private void applyIfPending() {
        if (pending()) {
            apply();
            settingChanged();
        }
    }

    private void edited() {
        refresh();
        settingChanged();
    }

    // -------------------------------------------------------------------------
    // What's installed, what's running, where

    private void refresh() {
        if (content == null) return;
        Setup.Installed installed = ai.setup().installed();
        Catalog.Platform platform = Catalog.Platform.current();
        runtimeRow.setText(Strings.AI_RUNTIME_ROW.formatted(platform.label(), "github.com/ggml-org/llama.cpp", Catalog.RUNTIME_LICENSE));
        runtimeState.setText(installed.server() == null ? Strings.AI_NOT_INSTALLED
                : installed.release() != null ? Strings.AI_INSTALLED_RELEASE.formatted(installed.release()) : Strings.AI_INSTALLED);
        modelRow.setText(Strings.AI_MODEL_ROW.formatted(Setup.size(Catalog.GEMMA_3_4B.bytes()),
                "huggingface.co/" + Catalog.GEMMA_3_4B.repo(), Catalog.GEMMA_3_4B.license()));
        modelState.setText(installed.model() == null ? Strings.AI_NOT_INSTALLED : Strings.AI_INSTALLED);

        // The fields of the options not chosen are greyed out.
        ollamaModel.setEnabled(ollama.isSelected());
        ollamaModelLabel.setEnabled(ollama.isSelected());
        customUrl.setEnabled(custom.isSelected());
        customUrlLabel.setEnabled(custom.isSelected());
        customModel.setEnabled(custom.isSelected());
        customModelLabel.setEnabled(custom.isSelected());

        // The download.
        AiService.Install install = ai.install();
        boolean busy = install.running();
        boolean localChosen = local.isSelected();
        if (installed.ready()) license.setSelected(true);
        license.setEnabled(!busy && localChosen && !installed.ready());
        download.setEnabled(!busy && localChosen && !installed.ready() && license.isSelected());
        download.setText(installed.server() != null || installed.model() != null ? Strings.AI_DOWNLOAD_REST : Strings.AI_DOWNLOAD);
        cancel.setEnabled(busy);
        progress.setVisible(busy);
        if (busy) {
            progress.setIndeterminate(install.total() <= 0);
            if (install.total() > 0) {
                progress.setValue((int) (1000 * install.done() / install.total()));
                progress.setString(Setup.size(install.done()) + " of " + Setup.size(install.total()));
            } else {
                progress.setString("");
            }
        }
        String stepText = install.step().isEmpty() ? (installed.ready() ? Strings.AI_READY : " ")
                : install.failed() ? Strings.AI_INSTALL_FAILED.formatted(install.step()) : install.step();
        if (!stepText.equals(step.getText())) step.setText(stepText);
        step.setVisible(!stepText.isBlank());
        step.setForeground(install.failed() ? Theme.PREFS_PROBLEM : UIManager.getColor("Label.foreground"));

        // The server.
        LocalServer server = ai.server();
        String statusText;
        boolean problem = false;
        if (ai.loading()) {
            statusText = Strings.AI_IS_LOADING.formatted("Gemma 3 4B");
        } else if (server != null) {
            double speed = ai.speed();
            statusText = Strings.AI_RUNNING.formatted(server.address(), server.pid(), speed > 0 ? Strings.AI_SPEED.formatted(speed) : "");
        } else if (ai.problem() != null) {
            statusText = ai.problem();
            problem = true;
        } else if (ai.settings().backend() != Backend.LOCAL) {
            statusText = Strings.AI_ELSEWHERE;
        } else {
            statusText = Strings.AI_STOPPED;
        }
        if (!statusText.equals(status.getText())) status.setText(statusText);
        status.setForeground(problem ? Theme.PREFS_PROBLEM : UIManager.getColor("Label.foreground"));
        start.setEnabled(localChosen && installed.ready() && server == null);
        stop.setEnabled(server != null);

        String folderText = Strings.AI_FOLDER_SIZE.formatted(ai.home().folder(), Setup.size(ai.home().sizeOnDisk()));
        if (!folderText.equals(folder.getText())) folder.setText(folderText);
    }

    private void remove() {
        int answer = JOptionPane.showConfirmDialog(content, Strings.AI_REMOVE_CONFIRM, Strings.PREFS_TITLE, JOptionPane.OK_CANCEL_OPTION);
        if (answer != JOptionPane.OK_OPTION) return;
        ai.cancelInstall();
        ai.stop();
        try {
            ai.home().removeDownloads();
        } catch (IOException e) {
            JOptionPane.showMessageDialog(content, e.getMessage(), Strings.PREFS_TITLE, JOptionPane.WARNING_MESSAGE);
        }
        license.setSelected(false);
        refresh();
    }

    private static void openFile(Path path) {
        try {
            if (!Files.exists(path)) Files.createDirectories(Files.isDirectory(path) || !path.toString().contains(".") ? path : path.getParent());
            if (Desktop.isDesktopSupported()) Desktop.getDesktop().open(Files.exists(path) ? path.toFile() : path.getParent().toFile());
        } catch (IOException | UnsupportedOperationException e) {
            JOptionPane.showMessageDialog(null, path.toString(), Strings.PREFS_TITLE, JOptionPane.INFORMATION_MESSAGE);
        }
    }

    private static JButton linkButton(String text, URI uri) {
        JButton b = new JButton("<html><u>" + text + "</u></html>");
        b.setBorderPainted(false);
        b.setContentAreaFilled(false);
        b.setFocusable(false);
        b.setForeground(Theme.PREFS_LINK);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setToolTipText(uri.toString());
        b.addActionListener(e -> {
            try {
                if (Desktop.isDesktopSupported()) Desktop.getDesktop().browse(uri);
            } catch (IOException | UnsupportedOperationException ex) {
                JOptionPane.showMessageDialog(null, uri.toString());
            }
        });
        return b;
    }
}
