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

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;

/**
 * PoetWrite's preferences, laid out like qBittorrent's options: a column
 * of categories down the left, each a large icon over its name, and the
 * chosen category's page on the right, in framed groups. OK, Cancel and
 * Apply along the bottom.
 *
 * Settings on a page wait for OK or Apply; Cancel forgets them. Buttons
 * that do something (download, start, open the folder) act straight away,
 * like buttons in qBittorrent's options do.
 *
 * One category for now, AI. A new one is a {@link Page} added to
 * {@link #pages}.
 */
final class PreferencesWindow {

    /** One category: its entry in the column, and its page. */
    abstract static class Page {
        private Runnable changed = () -> { };

        abstract String title();

        /** Its icon in the column, {@link Theme#PREFS_ICON_SIZE} square. */
        abstract Icon icon();

        /** The page; built once, when the window opens. */
        abstract JComponent content();

        /** Whether it has settings changed but not applied. */
        abstract boolean pending();

        /** Saves the changed settings. */
        abstract void apply();

        /** The window closed: stop listening for updates. */
        void closed() {
        }

        /** Call when a setting changes, so Apply can turn on or off. */
        final void settingChanged() {
            changed.run();
        }
    }

    private static PreferencesWindow open;

    private final JDialog dialog;
    private final List<Page> pages;
    private final JList<Page> column;
    private final CardLayout cards = new CardLayout();
    private final JPanel shown = new JPanel(cards);
    private final JButton apply = new JButton(Strings.PREFS_APPLY);

    /** Opens the preferences, or brings them forward if already open. */
    static void show(Component parent, AiService ai) {
        if (open != null) {
            open.dialog.toFront();
            return;
        }
        open = new PreferencesWindow(parent, List.of(new AiPreferences(ai)));
        open.dialog.setVisible(true);
    }

    private PreferencesWindow(Component parent, List<Page> pages) {
        this.pages = pages;
        dialog = new JDialog(SwingUtilities.getWindowAncestor(parent), Strings.PREFS_TITLE, Dialog.ModalityType.MODELESS);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        dialog.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                close();
            }
        });

        // The column of categories.
        DefaultListModel<Page> model = new DefaultListModel<>();
        pages.forEach(model::addElement);
        column = new JList<>(model);
        column.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        column.setCellRenderer(new CategoryRenderer());
        column.setFixedCellWidth(Theme.PREFS_COLUMN_WIDTH);
        column.addListSelectionListener(e -> {
            Page page = column.getSelectedValue();
            if (page != null) cards.show(shown, page.title());
        });
        JScrollPane columnScroll = new JScrollPane(column, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        columnScroll.setBorder(BorderFactory.createLineBorder(Theme.PREFS_FRAME));

        // The pages, one at a time, each in a frame that scrolls.
        for (Page page : pages) {
            page.changed = this::updateApply;
            JScrollPane scroll = new JScrollPane(page.content(), ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                    ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            scroll.setBorder(BorderFactory.createLineBorder(Theme.PREFS_FRAME));
            scroll.getVerticalScrollBar().setUnitIncrement(16);
            scroll.getViewport().setBackground(Theme.PREFS_PAGE_BACKGROUND);
            shown.add(scroll, page.title());
        }

        JPanel middle = new JPanel(new BorderLayout(Theme.PREFS_GAP, 0));
        middle.add(columnScroll, BorderLayout.WEST);
        middle.add(shown, BorderLayout.CENTER);

        // OK, Cancel, Apply.
        JButton ok = new JButton(Strings.PREFS_OK);
        JButton cancel = new JButton(Strings.PREFS_CANCEL);
        ok.addActionListener(e -> {
            applyAll();
            close();
        });
        cancel.addActionListener(e -> close());
        apply.addActionListener(e -> applyAll());
        Dimension buttonSize = new Dimension(Theme.PREFS_BUTTON_WIDTH, ok.getPreferredSize().height);
        for (JButton b : new JButton[]{ok, cancel, apply}) b.setPreferredSize(buttonSize);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.add(ok);
        buttons.add(cancel);
        buttons.add(apply);
        buttons.setBorder(BorderFactory.createEmptyBorder(Theme.PREFS_GAP, 0, 0, -8));

        JPanel root = new JPanel(new BorderLayout());
        root.setBorder(BorderFactory.createEmptyBorder(Theme.PREFS_GAP, Theme.PREFS_GAP, Theme.PREFS_GAP, Theme.PREFS_GAP));
        root.add(middle, BorderLayout.CENTER);
        root.add(buttons, BorderLayout.SOUTH);
        dialog.setContentPane(root);
        dialog.getRootPane().setDefaultButton(ok);
        dialog.getRootPane().registerKeyboardAction(e -> close(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);

        column.setSelectedIndex(0);
        updateApply();
        SwingUtilities.invokeLater(() -> {
            for (Component c : shown.getComponents()) {
                if (c instanceof JScrollPane s) s.getViewport().setViewPosition(new Point(0, 0));
            }
        });

        dialog.setSize(Theme.PREFS_SIZE);
        dialog.setMinimumSize(Theme.PREFS_MINIMUM_SIZE);
        dialog.setLocationRelativeTo(SwingUtilities.getWindowAncestor(parent));
    }

    private void applyAll() {
        for (Page page : pages) {
            if (page.pending()) page.apply();
        }
        updateApply();
    }

    private void updateApply() {
        apply.setEnabled(pages.stream().anyMatch(Page::pending));
    }

    /** Closes without applying: Cancel, Escape, the window's X. */
    private void close() {
        pages.forEach(Page::closed);
        dialog.dispose();
        if (open == this) open = null;
    }

    /** A category: its icon, large, above its name, both centred. */
    private static final class CategoryRenderer extends JPanel implements ListCellRenderer<Page> {
        private final JLabel icon = new JLabel();
        private final JLabel name = new JLabel();

        CategoryRenderer() {
            super(new BorderLayout(0, 4));
            setBorder(BorderFactory.createEmptyBorder(8, 4, 8, 4));
            icon.setHorizontalAlignment(SwingConstants.CENTER);
            name.setHorizontalAlignment(SwingConstants.CENTER);
            add(icon, BorderLayout.CENTER);
            add(name, BorderLayout.SOUTH);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Page> list, Page page, int index,
                                                      boolean selected, boolean focused) {
            icon.setIcon(page.icon());
            name.setText(page.title());
            name.setFont(list.getFont());
            setBackground(selected ? Theme.PREFS_SELECTION : list.getBackground());
            name.setForeground(selected ? Theme.PREFS_SELECTION_TEXT : list.getForeground());
            return this;
        }
    }

    // -------------------------------------------------------------------------
    // Building pages

    /**
     * A page's panel: groups stacked from the top, as wide as the frame, so
     * wrapped text wraps to it.
     */
    static final class PageContent extends JPanel implements Scrollable {
        PageContent() {
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBackground(Theme.PREFS_PAGE_BACKGROUND);
            setBorder(BorderFactory.createEmptyBorder(8, 10, 10, 10));
        }

        /** Adds a group, or a note, below the last. */
        PageContent section(JComponent c) {
            if (getComponentCount() > 0) add(Box.createVerticalStrut(Theme.PREFS_GROUP_GAP));
            c.setAlignmentX(LEFT_ALIGNMENT);
            add(c);
            return this;
        }

        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 16; }
        @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return r.height - 32; }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }

    /**
     * A titled group: its name, then its settings in a lightly shaded box
     * with rounded corners, like a group box in qBittorrent. Groups nest.
     */
    static final class Group extends JPanel {
        private final JPanel box;

        Group(String title) {
            setLayout(new BorderLayout(0, 4));
            setOpaque(false);
            JLabel heading = new JLabel(title);
            heading.setForeground(Theme.PREFS_HEADING);
            add(heading, BorderLayout.NORTH);

            box = new JPanel() {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    int arc = Theme.PREFS_GROUP_ARC;
                    g2.setColor(Theme.PREFS_GROUP_BACKGROUND);
                    g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
                    g2.setColor(Theme.PREFS_GROUP_BORDER);
                    g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
                    g2.dispose();
                }
            };
            box.setOpaque(false);
            box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
            box.setBorder(BorderFactory.createEmptyBorder(8, 10, 9, 10));
            add(box, BorderLayout.CENTER);
        }

        /** Adds a line of the group: a check box, a row of buttons, a note. */
        Group add(JComponent c) {
            c.setAlignmentX(LEFT_ALIGNMENT);
            box.add(c);
            return this;
        }

        /** Adds a line set in from the left, under the option it belongs to. */
        Group indented(JComponent c) {
            Line holder = new Line(new BorderLayout());
            holder.setBorder(BorderFactory.createEmptyBorder(0, Theme.PREFS_INDENT, 0, 0));
            holder.add(c, BorderLayout.CENTER);
            return add(holder);
        }

        Group gap() {
            return add((JComponent) Box.createVerticalStrut(Theme.PREFS_LINE_GAP));
        }

        @Override public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
        }
    }

    /** Components side by side, left aligned, centred vertically. */
    static JComponent row(Component... parts) {
        Line row = new Line(null);
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) row.add(Box.createHorizontalStrut(6));
            if (parts[i] instanceof JComponent c) {
                c.setAlignmentY(Component.CENTER_ALIGNMENT);
                c.setMaximumSize(c.getPreferredSize());     // side by side at their own size
                if (c instanceof JToggleButton) c.setOpaque(false);
            }
            row.add(parts[i]);
        }
        row.add(Box.createHorizontalGlue());
        row.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
        return row;
    }

    /** One thing on the left, another pushed to the right. */
    static JComponent spread(JComponent left, JComponent right) {
        Line row = new Line(new BorderLayout(12, 0));
        row.setBorder(BorderFactory.createEmptyBorder(2, 0, 4, 0));
        row.add(left, BorderLayout.CENTER);
        row.add(right, BorderLayout.EAST);
        return row;
    }

    /** Text that wraps to the page's width. */
    static JTextArea wrapping(String text) {
        JTextArea area = new JTextArea(text);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
        area.setFont(UIManager.getFont("Label.font"));
        area.setForeground(UIManager.getColor("Label.foreground"));
        // Changing the text mustn't scroll the page to it.
        ((javax.swing.text.DefaultCaret) area.getCaret()).setUpdatePolicy(javax.swing.text.DefaultCaret.NEVER_UPDATE);
        return area;
    }

    /** A note in grey italics, like qBittorrent's "requires restart". */
    static JTextArea note(String text) {
        JTextArea area = wrapping(text);
        area.setFont(area.getFont().deriveFont(Font.ITALIC));
        area.setForeground(Theme.PREFS_NOTE);
        return area;
    }

    /** A line of a group: as wide as there's room for, never taller than it needs. */
    private static final class Line extends JPanel {
        Line(LayoutManager layout) {
            super(layout);
            setOpaque(false);
        }

        @Override public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
        }
    }
}
