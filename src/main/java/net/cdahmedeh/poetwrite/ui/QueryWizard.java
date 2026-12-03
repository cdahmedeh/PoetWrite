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

import com.formdev.flatlaf.extras.FlatSVGIcon;
import net.cdahmedeh.poetwrite.ui.WizardFlow.Choice;

import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Wizard-style chained autocomplete, driven entirely by the keyboard.
 * Ported from the first PoetWrite, looks and keys unchanged.
 *
 * <pre>
 *   Up / Down     move the highlight in the active (rightmost) pane
 *   Enter         commit the highlighted row; the next pane appears,
 *                 or the wizard finishes if it was the last
 *   Escape, Left  go back a pane (closes the wizard at the first)
 *   Backspace     deletes typed text; in an empty field, goes back a pane
 *   typing        searches again in the active pane's field
 *   click         on an earlier pane goes back to it
 *   double-click  commits a row
 * </pre>
 *
 * Panes sit side by side, sharing single 1px borders. While a row is
 * highlighted, its preview (if any) shows in a box to the right, styled
 * like the hover popups.
 *
 * The content comes from a {@link WizardFlow}. Host it in a window
 * anchored at the caret ({@link WizardPopup}).
 */
final class QueryWizard extends JPanel {

    /** Placeholder row while a pane's rows are on their way. */
    private static final Object LOADING = new Object();

    private static final Map<String, Icon> ICONS = new HashMap<>();
    private static final String SEARCH_ICON = "icons/search.svg";

    private final WizardFlow flow;
    private final Runnable layoutChanged;
    private final List<Pane> panes = new ArrayList<>();
    private JComponent previewBox;

    /**
     * @param layoutChanged called when panes or the preview come or go, so
     *                      the host can resize its window
     */
    QueryWizard(WizardFlow flow, Runnable layoutChanged) {
        this.flow = flow;
        this.layoutChanged = layoutChanged;
        setLayout(new BoxLayout(this, BoxLayout.X_AXIS));
        setBorder(BorderFactory.createLineBorder(Theme.WIZARD_BORDER));   // one outer border;
        setBackground(Theme.WIZARD_BACKGROUND);                            // children draw 1px dividers
        setOpaque(true);
        setFocusable(true);     // has the keys when the active pane has no field
        setFont(new Font(Theme.EDITOR_FONT_NAME, Font.PLAIN, Theme.WIZARD_FONT_SIZE));
        installKeyBindings();
        push();
    }

    /** Call once the host window is showing. */
    void focusActivePane() {
        activePane().takeFocus();
    }

    /** Stops the animations. Call when the host closes. */
    void dispose() {
        for (Pane pane : panes) pane.stopDots();
    }

    // -------------------------------------------------------------------------
    // Flow

    private Pane activePane() {
        return panes.get(panes.size() - 1);
    }

    /** The choices committed in the panes before this one. */
    private List<Choice> chainBefore(Pane pane) {
        List<Choice> chain = new ArrayList<>();
        for (Pane p : panes) {
            if (p == pane) break;
            chain.add(p.committed);
        }
        return chain;
    }

    private void push() {
        if (!panes.isEmpty()) activePane().setActive(false);
        Pane pane = new Pane(flow.searches(chainBefore(null)));
        panes.add(pane);
        pane.setBorder(divider(panes.size() == 1));
        removePreview();
        add(pane);
        pane.refresh();
        pane.takeFocus();
        changed();
    }

    private void commit() {
        Pane active = activePane();
        Choice chosen = active.selected();
        if (chosen == null) return;
        active.committed = chosen;

        List<Choice> chain = chainBefore(null);
        if (flow.hasNext(chain)) {
            push();
        } else {
            flow.finish(chain);
        }
    }

    private void back() {
        if (panes.size() == 1) {
            flow.cancel();
            return;
        }
        Pane removed = panes.remove(panes.size() - 1);
        remove(removed);
        removed.stopDots();
        reactivateLast();
    }

    private void rewindTo(Pane target) {
        while (panes.size() > 1 && activePane() != target) {
            Pane removed = panes.remove(panes.size() - 1);
            remove(removed);
            removed.stopDots();
        }
        reactivateLast();
    }

    private void reactivateLast() {
        Pane active = activePane();
        active.committed = null;
        active.setActive(true);
        active.takeFocus();
        showPreview(active.selected());
        changed();
    }

    private void changed() {
        revalidate();
        repaint();
        layoutChanged.run();
    }

    // -------------------------------------------------------------------------
    // Preview box

    private void showPreview(Choice choice) {
        removePreview();
        if (choice != null && choice.preview() != null) {
            JLabel content = new JLabel("<html><div style='width:" + (Theme.WIZARD_PREVIEW_WIDTH - 26) + "px'>"
                    + choice.preview() + "</div></html>");
            content.setFont(getFont());
            content.setForeground(Theme.POPUP_TEXT);
            content.setVerticalAlignment(JLabel.TOP);
            content.setOpaque(false);

            JPanel box = new JPanel(new BorderLayout());
            box.setBorder(BorderFactory.createCompoundBorder(divider(false),
                    BorderFactory.createEmptyBorder(8, 10, 8, 10)));
            box.setBackground(Theme.POPUP_BACKGROUND);
            box.add(content, BorderLayout.CENTER);

            // Never shorter than a pane, but taller if the preview needs it.
            int height = Math.max(Theme.WIZARD_PANE_HEIGHT, content.getPreferredSize().height + 16);
            Dimension size = new Dimension(Theme.WIZARD_PREVIEW_WIDTH, height);
            box.setPreferredSize(size);
            box.setMinimumSize(size);
            box.setMaximumSize(size);
            box.setAlignmentY(TOP_ALIGNMENT);
            previewBox = box;
            add(box);
        }
        changed();
    }

    private void removePreview() {
        if (previewBox != null) {
            remove(previewBox);
            previewBox = null;
        }
    }

    /** A 1px line on the left edge only, so neighbouring boxes share one line. */
    private static Border divider(boolean first) {
        return first ? BorderFactory.createEmptyBorder()
                : BorderFactory.createMatteBorder(0, 1, 0, 0, Theme.WIZARD_BORDER);
    }

    // -------------------------------------------------------------------------
    // Keys

    private void installKeyBindings() {
        // On the ancestor map, so they fire whether focus is on this panel or
        // in a pane's field, except for keys the field binds itself (Enter,
        // Backspace, Left), which it routes back here.
        InputMap inputs = getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
        ActionMap actions = getActionMap();
        bind(inputs, actions, "DOWN", () -> activePane().move(+1));
        bind(inputs, actions, "UP", () -> activePane().move(-1));
        bind(inputs, actions, "ENTER", this::commit);
        bind(inputs, actions, "ESCAPE", this::back);
        bind(inputs, actions, "LEFT", this::back);
        bind(inputs, actions, "BACK_SPACE", this::back);
    }

    private static void bind(InputMap inputs, ActionMap actions, String key, Runnable action) {
        String name = "wizard-" + key;
        inputs.put(KeyStroke.getKeyStroke(key), name);
        actions.put(name, new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    // -------------------------------------------------------------------------
    // One pane

    private final class Pane extends JPanel {
        final JTextField field;     // null when the pane doesn't search
        final DefaultListModel<Object> model = new DefaultListModel<>();
        final JList<Object> list = new JList<>(model);
        Choice committed;

        Timer dots;
        int dotCount = 1;
        long latestRequest;         // replies to older requests are dropped

        Pane(boolean searches) {
            super(new BorderLayout());
            setBackground(Theme.WIZARD_BACKGROUND);

            list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            list.setFocusable(false);           // keys stay on the field or the wizard
            list.setCellRenderer(new Renderer());
            list.setBackground(Theme.WIZARD_BACKGROUND);
            list.setSelectionBackground(Theme.WIZARD_SELECTION);
            list.setFont(QueryWizard.this.getFont());
            list.addListSelectionListener(e -> {
                if (!e.getValueIsAdjusting() && isActive()) showPreview(selected());
            });
            list.addMouseListener(new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) {
                    if (!isActive()) rewindTo(Pane.this);
                }

                @Override public void mouseClicked(MouseEvent e) {
                    if (isActive() && e.getClickCount() == 2) commit();
                }
            });

            if (searches) {
                field = new JTextField();
                field.setFont(QueryWizard.this.getFont());
                field.setBackground(Theme.WIZARD_FIELD_BACKGROUND);
                field.putClientProperty("JTextField.placeholderText", Strings.WIZARD_PLACEHOLDER);
                field.setBorder(BorderFactory.createEmptyBorder(6, Theme.WIZARD_ICON_GAP, 5, 6));
                field.getDocument().addDocumentListener(new DocumentListener() {
                    @Override public void insertUpdate(DocumentEvent e) { refresh(); }
                    @Override public void removeUpdate(DocumentEvent e) { refresh(); }
                    @Override public void changedUpdate(DocumentEvent e) { refresh(); }
                });
                field.addActionListener(e -> commit());
                emptyBackspaceGoesBack(field);

                // A magnifying glass before the field, like a search box.
                JLabel glass = new JLabel(icon(SEARCH_ICON));
                glass.setBorder(BorderFactory.createEmptyBorder(0, 9, 0, 0));
                JPanel search = new JPanel(new BorderLayout());
                search.setBackground(Theme.WIZARD_FIELD_BACKGROUND);
                search.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.WIZARD_BORDER));
                search.add(glass, BorderLayout.WEST);
                search.add(field, BorderLayout.CENTER);
                add(search, BorderLayout.NORTH);
            } else {
                field = null;
            }

            JScrollPane scroll = new JScrollPane(list);
            scroll.setBorder(BorderFactory.createEmptyBorder());
            scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            add(scroll, BorderLayout.CENTER);

            Dimension size = new Dimension(Theme.WIZARD_PANE_WIDTH, Theme.WIZARD_PANE_HEIGHT);
            setPreferredSize(size);
            setMinimumSize(size);
            setMaximumSize(size);
            setAlignmentY(TOP_ALIGNMENT);
        }

        /** Backspace deletes text; once the field is empty, it goes back a pane. */
        private void emptyBackspaceGoesBack(JTextField field) {
            KeyStroke backspace = KeyStroke.getKeyStroke("BACK_SPACE");
            Object key = field.getInputMap().get(backspace);
            Action original = key == null ? null : field.getActionMap().get(key);
            field.getInputMap().put(backspace, "wizard-backspace");
            field.getActionMap().put("wizard-backspace", new AbstractAction() {
                @Override public void actionPerformed(ActionEvent e) {
                    if (field.getText().isEmpty()) back();
                    else if (original != null) original.actionPerformed(e);
                }
            });
        }

        boolean isActive() {
            return activePane() == this;
        }

        /** Asks the flow for this pane's rows, showing "Searching..." until they come. */
        void refresh() {
            long request = ++latestRequest;
            showSearching();
            flow.rows(chainBefore(this), field == null ? "" : field.getText().strip(), rows -> {
                if (request == latestRequest && panes.contains(this)) apply(rows);
            });
        }

        /**
         * A non-selectable "Searching..." row, but only if the pane is
         * empty: results from the previous keystroke stay up meanwhile.
         */
        private void showSearching() {
            if (!model.isEmpty()) return;
            if (dots == null) {
                dots = new Timer(Theme.WIZARD_DOTS_MS, e -> {
                    dotCount = dotCount % 3 + 1;
                    list.repaint();
                });
            }
            dotCount = 1;
            dots.start();
            model.addElement(LOADING);
            list.setSelectedIndex(0);
        }

        void stopDots() {
            if (dots != null) dots.stop();
        }

        void apply(List<Choice> rows) {
            stopDots();
            model.clear();
            boolean icons = false;
            for (Choice row : rows) {
                model.addElement(row);
                icons |= row.icon() != null;
            }
            list.putClientProperty("wizard.icons", icons);     // icon-less rows indent to line up

            int first = firstEnabled();
            if (first >= 0) list.setSelectedIndex(first);
            else list.clearSelection();
            if (isActive()) showPreview(selected());
            layoutChanged.run();
        }

        private int firstEnabled() {
            for (int i = 0; i < model.size(); i++) {
                if (model.get(i) instanceof Choice c && c.enabled()) return i;
            }
            return -1;
        }

        Choice selected() {
            return list.getSelectedValue() instanceof Choice c && c.enabled() ? c : null;
        }

        void move(int direction) {
            for (int i = list.getSelectedIndex() + direction; i >= 0 && i < model.size(); i += direction) {
                if (model.get(i) instanceof Choice c && c.enabled()) {
                    list.setSelectedIndex(i);
                    list.ensureIndexIsVisible(i);
                    return;
                }
            }
        }

        void setActive(boolean active) {
            if (field != null) {
                field.setEditable(active);
                field.setFocusable(active);
            }
            list.repaint();
        }

        void takeFocus() {
            if (field != null) field.requestFocusInWindow();
            else QueryWizard.this.requestFocusInWindow();
        }

        private final class Renderer extends DefaultListCellRenderer {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean selected, boolean focused) {
                if (value == LOADING) {
                    JLabel label = (JLabel) super.getListCellRendererComponent(
                            list, Strings.WIZARD_SEARCHING + ".".repeat(dotCount), index, selected, false);
                    label.setIcon(null);
                    label.setBorder(BorderFactory.createEmptyBorder(4, 9, 4, 9));
                    label.setForeground(Theme.WIZARD_STATUS_TEXT);
                    return label;
                }

                Choice choice = (Choice) value;
                boolean highlighted = selected && choice.enabled();
                JLabel label = (JLabel) super.getListCellRendererComponent(
                        list, choice.label(), index, highlighted, false);
                label.setOpaque(true);      // a detail row turns it off; this renderer is shared
                label.setIcon(icon(choice.icon()));
                label.setIconTextGap(Theme.WIZARD_ICON_GAP);

                boolean paneHasIcons = Boolean.TRUE.equals(list.getClientProperty("wizard.icons"));
                int indent = paneHasIcons && choice.icon() == null ? Theme.WIZARD_ICON_SIZE + Theme.WIZARD_ICON_GAP : 0;
                label.setBorder(BorderFactory.createEmptyBorder(4, 9 + indent, 4, 9));

                style(label, choice);
                return choice.detail() == null ? label : withDetail(label, choice.detail());
            }

            private void style(JLabel label, Choice choice) {
                label.setForeground(!choice.enabled() ? Theme.WIZARD_STATUS_TEXT
                        : choice.muted() ? Theme.WIZARD_MUTED_TEXT : Theme.WIZARD_TEXT);
            }

            // A row with grey text at its right edge: the word, then "2~".
            private final JPanel detailRow = new JPanel(new BorderLayout());
            private final JLabel detailText = new JLabel();

            private Component withDetail(JLabel label, String detail) {
                detailRow.removeAll();
                detailRow.add(label, BorderLayout.CENTER);
                detailRow.add(detailText, BorderLayout.EAST);
                detailRow.setBackground(label.getBackground());
                detailRow.setOpaque(true);
                label.setOpaque(false);
                Insets insets = label.getBorder().getBorderInsets(label);
                label.setBorder(BorderFactory.createEmptyBorder(insets.top, insets.left, insets.bottom, 0));
                detailText.setText(detail);
                detailText.setFont(label.getFont());
                detailText.setForeground(Theme.WIZARD_DETAIL_TEXT);
                detailText.setBorder(BorderFactory.createEmptyBorder(0, Theme.WIZARD_ICON_GAP, 0, 9));
                return detailRow;
            }
        }
    }

    /** SVG icons at half opacity, cached: the renderer runs per row per repaint. */
    private static Icon icon(String path) {
        if (path == null) return null;
        return ICONS.computeIfAbsent(path, resource -> {
            FlatSVGIcon svg = new FlatSVGIcon(resource, Theme.WIZARD_ICON_SIZE, Theme.WIZARD_ICON_SIZE);
            svg.setColorFilter(new FlatSVGIcon.ColorFilter(colour -> new Color(colour.getRed(), colour.getGreen(),
                    colour.getBlue(), Math.round(colour.getAlpha() * Theme.WIZARD_ICON_OPACITY))));
            return svg;
        });
    }
}
