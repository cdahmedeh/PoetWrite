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

import net.cdahmedeh.poetwrite.analysis.PoemAnalyzer;
import net.cdahmedeh.poetwrite.file.PoemFile;
import net.cdahmedeh.poetwrite.poem.PoemParser;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The application window: title bar with the Poem menu, the gutter and the
 * editor. Ctrl+Space opens the autocomplete wizard at the caret.
 *
 * Everything here runs on the Event Dispatch Thread, file reads and writes
 * included. Poems are a few kilobytes, so that takes no noticeable time.
 * See docs/decisions.md if that ever stops being true.
 *
 * The rule for unsaved changes: anything that would throw away the editor's
 * text (New, Open, Exit, closing the window) asks first, offering Save,
 * Don't Save or Cancel.
 */
public final class MainWindow {

    private final JFrame frame = new JFrame(Strings.APP_NAME);
    private final EditorArea editor = new EditorArea();
    private final PoemGutter gutter = new PoemGutter(editor);
    private final Worker worker = new Worker();
    // PoetWrite's AI: set up and started only when asked for.
    private final AiService ai = new AiService();
    private final AnalysisRunner analysis = new AnalysisRunner(worker, editor::getText, result -> {
        gutter.setAnalysis(result);
        editor.setAnalysis(result);
    });

    // What's on disk. Replaced, never changed, on every open and save.
    private PoemFile file = PoemFile.untitled();

    // Where the file choosers start. Follows the last file opened or saved.
    private File lastFolder;

    public MainWindow() {
        Runtime.getRuntime().addShutdownHook(new Thread(ai::stop, "PoetWrite AI shutdown"));
        buildFrame();
        buildEditor();
        buildMenu();
        updateTitle();
    }

    public void show() {
        frame.setVisible(true);
        editor.requestFocusInWindow();
        analysis.start();
    }

    // -------------------------------------------------------------------------
    // Building the window

    private void buildFrame() {
        frame.setIconImage(Icons.appIcon());
        frame.setLayout(new BorderLayout());

        // The default size is taller than some screens. Fit it to the screen
        // and centre it.
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        frame.setSize(
                Math.min(Theme.WINDOW_WIDTH, screen.width),
                Math.min(Theme.WINDOW_HEIGHT, screen.height));
        frame.setLocationRelativeTo(null);

        // Closing goes through requestExit() so unsaved changes get a prompt.
        frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                requestExit();
            }
        });
    }

    private void buildEditor() {
        JScrollPane scrollPane = new JScrollPane(editor);
        scrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scrollPane.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);

        // No focus ring, and a single line under the title bar instead of
        // a full border.
        scrollPane.putClientProperty("FlatLaf.style", "focusWidth: 0; focusColor: $ScrollPane.borderColor");
        scrollPane.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.DIVIDER));

        // The gutter, and the header strip above it and above the text.
        scrollPane.setRowHeaderView(gutter);
        scrollPane.setColumnHeaderView(gutter.createTextHeader());
        scrollPane.setCorner(ScrollPaneConstants.UPPER_LEFT_CORNER, gutter.createHeader());

        frame.add(scrollPane, BorderLayout.CENTER);

        editor.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e)  { textChanged(); }
            @Override public void removeUpdate(DocumentEvent e)  { textChanged(); }
            @Override public void changedUpdate(DocumentEvent e) { /* style changes only */ }
        });
        updateNumbering();

        // Ctrl+Space (Cmd+Space is Spotlight on macOS, so Ctrl everywhere).
        String openWizard = "poetwrite-open-wizard";
        editor.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, InputEvent.CTRL_DOWN_MASK), openWizard);
        editor.getActionMap().put(openWizard, new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) {
                openWizard();
            }
        });
        installRightClick();
    }

    /** Opens the autocomplete wizard at the caret. */
    private void openWizard() {
        WizardPopup.show(editor, close -> new WordWizard(editor, analysis.latest(), worker, ai, close, false));
    }

    /**
     * A right-click opens the same wizard at the mouse, with cut, copy and
     * paste first, as a context menu has them. The caret moves to the
     * click, unless the click is in the selection.
     */
    private void installRightClick() {
        editor.setPopupMenu(null);      // RSyntaxTextArea's own menu
        editor.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mousePressed(java.awt.event.MouseEvent e) { maybeOpen(e); }
            @Override public void mouseReleased(java.awt.event.MouseEvent e) { maybeOpen(e); }

            // The menu's trigger is the press on some systems, the release on others.
            private void maybeOpen(java.awt.event.MouseEvent e) {
                if (!e.isPopupTrigger()) return;
                int offset = editor.viewToModel2D(e.getPoint());
                if (offset >= 0 && (offset < editor.getSelectionStart() || offset > editor.getSelectionEnd())) {
                    editor.setCaretPosition(offset);
                }
                editor.requestFocusInWindow();
                WizardPopup.show(editor, close -> new WordWizard(editor, analysis.latest(), worker, ai, close, true),
                        e.getPoint());
            }
        });
    }

    /**
     * Line numbers are recomputed right away, on every edit: parsing a poem
     * takes well under a millisecond. Syllables and rhymes follow from the
     * background once typing pauses.
     */
    private void textChanged() {
        updateTitle();
        updateNumbering();
        analysis.textChanged();
    }

    private void updateNumbering() {
        gutter.setNumbering(PoemAnalyzer.number(PoemParser.parse(editor.getText())));
    }

    private void buildMenu() {
        int shortcut = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();

        JMenu poemMenu = new JMenu(Strings.MENU_POEM);
        poemMenu.setIcon(Icons.poemMenu());

        poemMenu.add(menuItem(Strings.MENU_NEW, Icons.newPoem(),
                KeyStroke.getKeyStroke(KeyEvent.VK_N, shortcut), this::newPoem));
        poemMenu.add(menuItem(Strings.MENU_OPEN, Icons.open(),
                KeyStroke.getKeyStroke(KeyEvent.VK_O, shortcut), this::openWithChooser));
        poemMenu.add(menuItem(Strings.MENU_SAVE, Icons.save(),
                KeyStroke.getKeyStroke(KeyEvent.VK_S, shortcut), this::save));
        poemMenu.add(menuItem(Strings.MENU_SAVE_AS, Icons.saveAs(),
                KeyStroke.getKeyStroke(KeyEvent.VK_S, shortcut | InputEvent.SHIFT_DOWN_MASK), this::saveAs));
        poemMenu.addSeparator();
        poemMenu.add(menuItem(Strings.MENU_PREFERENCES, Icons.preferences(),
                KeyStroke.getKeyStroke(KeyEvent.VK_COMMA, shortcut), () -> PreferencesWindow.show(frame, ai)));
        poemMenu.addSeparator();
        poemMenu.add(menuItem(Strings.MENU_EXIT, Icons.exit(),
                KeyStroke.getKeyStroke(KeyEvent.VK_Q, shortcut | InputEvent.ALT_DOWN_MASK), this::requestExit));

        // On a Mac, the application menu's Settings... too.
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.APP_PREFERENCES)) {
            Desktop.getDesktop().setPreferencesHandler(e -> PreferencesWindow.show(frame, ai));
        }

        JMenuBar menuBar = new JMenuBar();
        menuBar.add(poemMenu);
        frame.setJMenuBar(menuBar);
    }

    private static JMenuItem menuItem(String label, Icon icon, KeyStroke accelerator, Runnable action) {
        JMenuItem item = new JMenuItem(label, icon);
        item.setAccelerator(accelerator);
        item.addActionListener(e -> action.run());
        return item;
    }

    // -------------------------------------------------------------------------
    // Menu actions

    private void newPoem() {
        if (!confirmDiscardChanges()) {
            return;
        }
        load(PoemFile.untitled());
    }

    private void openWithChooser() {
        if (!confirmDiscardChanges()) {
            return;
        }

        JFileChooser chooser = createChooser(Strings.CHOOSER_OPEN_TITLE);
        if (chooser.showOpenDialog(frame) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        open(chooser.getSelectedFile().toPath());
    }

    /**
     * Opens a file without asking about unsaved changes. Used directly for a
     * file passed on the command line, when nothing has been typed yet.
     */
    public void open(Path path) {
        try {
            load(PoemFile.read(path));
            rememberFolder(path);
        } catch (CharacterCodingException e) {
            showError(Strings.ERROR_OPEN_TITLE, Strings.ERROR_NOT_UTF8.formatted(path.getFileName()));
        } catch (IOException e) {
            showError(Strings.ERROR_OPEN_TITLE, Strings.ERROR_IO.formatted(path.getFileName(), describe(e)));
        }
    }

    /**
     * @return true if the poem was saved
     */
    private boolean save() {
        if (file.isUntitled()) {
            return saveAs();
        }
        return writeTo(file.path());
    }

    /**
     * @return true if the poem was saved
     */
    private boolean saveAs() {
        JFileChooser chooser = createChooser(Strings.CHOOSER_SAVE_TITLE);
        chooser.setSelectedFile(new File(chooser.getCurrentDirectory(), suggestedFileName()));

        if (chooser.showSaveDialog(frame) != JFileChooser.APPROVE_OPTION) {
            return false;
        }

        Path target = withDefaultExtension(chooser.getSelectedFile().toPath(), chosenExtension(chooser));

        if (Files.exists(target) && !confirmOverwrite(target)) {
            return false;
        }
        return writeTo(target);
    }

    private void requestExit() {
        if (!confirmDiscardChanges()) {
            return;
        }
        ai.shutdown();
        frame.dispose();
        System.exit(0);
    }

    // -------------------------------------------------------------------------
    // Helpers

    /**
     * Puts a file's text in the editor. Clears the undo history, so undo
     * can't step back into the previous poem.
     */
    private void load(PoemFile newFile) {
        file = newFile;
        editor.setText(newFile.text());
        editor.setCaretPosition(0);
        editor.discardAllEdits();
        editor.poemLoaded();
        updateTitle();
    }

    private boolean writeTo(Path target) {
        try {
            file = file.write(target, editor.getText());
            rememberFolder(target);
            updateTitle();
            return true;
        } catch (IOException e) {
            showError(Strings.ERROR_SAVE_TITLE, Strings.ERROR_IO.formatted(target.getFileName(), describe(e)));
            return false;
        }
    }

    private boolean isModified() {
        return file.isModified(editor.getText());
    }

    private void updateTitle() {
        boolean modified = isModified();

        if (file.isUntitled() && !modified) {
            frame.setTitle(Strings.APP_NAME);
            return;
        }

        String title = Strings.TITLE_WITH_FILE.formatted(file.displayName());
        frame.setTitle(modified ? title + Strings.TITLE_UNSAVED_SUFFIX : title);
    }

    /**
     * Asks what to do with unsaved changes before they'd be thrown away.
     *
     * @return true if it's fine to go ahead: nothing was changed, the user
     *         saved, or the user chose not to save
     */
    private boolean confirmDiscardChanges() {
        if (!isModified()) {
            return true;
        }

        Object[] options = {Strings.UNSAVED_SAVE, Strings.UNSAVED_DONT_SAVE, Strings.UNSAVED_CANCEL};
        int choice = JOptionPane.showOptionDialog(frame,
                Strings.UNSAVED_PROMPT.formatted(file.displayName()),
                Strings.UNSAVED_TITLE,
                JOptionPane.YES_NO_CANCEL_OPTION,
                JOptionPane.QUESTION_MESSAGE,
                null, options, options[0]);

        return switch (choice) {
            case 0 -> save();    // Save. Only go ahead if it actually saved.
            case 1 -> true;      // Don't Save.
            default -> false;    // Cancel, or the dialog was closed.
        };
    }

    private boolean confirmOverwrite(Path target) {
        int choice = JOptionPane.showConfirmDialog(frame,
                Strings.OVERWRITE_PROMPT.formatted(target.getFileName()),
                Strings.OVERWRITE_TITLE,
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        return choice == JOptionPane.YES_OPTION;
    }

    private JFileChooser createChooser(String title) {
        JFileChooser chooser = new JFileChooser(lastFolder);
        chooser.setDialogTitle(title);

        FileNameExtensionFilter poems = new FileNameExtensionFilter(Strings.FILTER_POEM, PoemFile.EXTENSION);
        FileNameExtensionFilter text = new FileNameExtensionFilter(Strings.FILTER_TEXT, "txt");
        chooser.addChoosableFileFilter(poems);
        chooser.addChoosableFileFilter(text);
        chooser.setFileFilter(poems);

        return chooser;
    }

    private String suggestedFileName() {
        return file.isUntitled()
                ? PoemFile.UNTITLED_NAME + "." + PoemFile.EXTENSION
                : file.path().getFileName().toString();
    }

    /**
     * The extension of the filter picked in the chooser: "txt" for text
     * files, "poem" otherwise (including "All Files").
     */
    private static String chosenExtension(JFileChooser chooser) {
        if (chooser.getFileFilter() instanceof FileNameExtensionFilter filter) {
            return filter.getExtensions()[0];
        }
        return PoemFile.EXTENSION;
    }

    /**
     * "sonnet" becomes "sonnet.poem". Names that already have an extension,
     * like "notes.txt", are left alone.
     */
    private static Path withDefaultExtension(Path path, String extension) {
        String name = path.getFileName().toString();
        if (name.contains(".")) {
            return path;
        }
        return path.resolveSibling(name + "." + extension);
    }

    private void rememberFolder(Path path) {
        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) {
            lastFolder = parent.toFile();
        }
    }

    private void showError(String title, String message) {
        JOptionPane.showMessageDialog(frame, message, title, JOptionPane.ERROR_MESSAGE);
    }

    private static String describe(IOException e) {
        return e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
    }
}
