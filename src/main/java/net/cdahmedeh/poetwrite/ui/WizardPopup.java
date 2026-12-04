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

import com.formdev.flatlaf.ui.FlatNativeWindowsLibrary;
import com.formdev.flatlaf.util.SystemInfo;

import javax.swing.*;
import javax.swing.text.BadLocationException;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.Rectangle2D;
import java.util.function.Function;

/**
 * The window a {@link QueryWizard} lives in: borderless, just under the
 * caret (or the mouse, for a right-click), with the native drop shadow and,
 * on Windows 11, rounded corners. Closes when the wizard finishes or is
 * cancelled, or when it loses focus. One at a time.
 *
 * It shows the wizard's previews in the editor, and moves out of their way:
 * below the text being previewed if there's room, else above it.
 */
final class WizardPopup {

    // Gap between the caret's row and the window.
    private static final int CARET_GAP = 2;

    // DWM's small rounded corners, for FlatNativeWindowsLibrary.
    private static final int ROUND_SMALL = 3;

    private static WizardPopup open;

    private final EditorArea editor;
    private final JWindow window;
    private final QueryWizard wizard;
    private boolean closed;

    /**
     * Opens the wizard at the editor's caret, closing any already open.
     *
     * @param flow makes the wizard's flow, given the action that closes it
     */
    static void show(EditorArea editor, Function<Runnable, WizardFlow> flow) {
        show(editor, flow, null);
    }

    /**
     * Opens the wizard, closing any already open.
     *
     * @param at where the mouse was right-clicked, in the editor, for a
     *           wizard that follows the pointer; null for one at the caret,
     *           driven by the keys
     */
    static void show(EditorArea editor, Function<Runnable, WizardFlow> flow, Point at) {
        if (open != null) open.close();
        open = new WizardPopup(editor, flow, at);
    }

    private WizardPopup(EditorArea editor, Function<Runnable, WizardFlow> flow, Point at) {
        this.editor = editor;
        window = new JWindow(SwingUtilities.getWindowAncestor(editor));
        window.setType(Window.Type.POPUP);          // before anything packs the window
        window.setFocusableWindowState(true);

        wizard = new QueryWizard(flow.apply(this::close), new QueryWizard.Preview() {
            @Override public boolean show(Edit edit) {
                if (edit == null) {
                    editor.clearPreview();
                    return false;
                }
                boolean shown = editor.preview(edit);
                if (shown) SwingUtilities.invokeLater(WizardPopup.this::clearOfPreview);
                return shown;
            }

            @Override public void apply(Edit edit) {
                editor.apply(edit);
            }
        }, this::fit);
        wizard.setPointer(at != null);
        window.add(wizard);
        window.pack();
        roundCorners();
        window.setLocation(at != null ? atPoint(at) : belowCaret());

        window.addWindowFocusListener(new WindowAdapter() {
            @Override public void windowLostFocus(WindowEvent e) {
                close();
            }
        });

        window.setVisible(true);
        wizard.focusActivePane();
    }

    /** Resizes the window to the wizard, keeping it on screen. */
    private void fit() {
        if (closed || !window.isShowing()) return;
        // Resizing a window can blink it on Windows, so only when the size changes.
        if (window.getPreferredSize().equals(window.getSize())) return;
        window.pack();
        Point at = onScreen(window.getLocation(), window.getSize());
        if (!at.equals(window.getLocation())) window.setLocation(at);
    }

    private void close() {
        if (closed) return;
        closed = true;
        wizard.dispose();
        window.dispose();
        if (open == this) open = null;
        editor.requestFocusInWindow();
    }

    /**
     * Moves the window off the text being previewed: below it if it fits
     * on the screen, else above it, else it stays. It leaves a line's room
     * below, so text being written in doesn't push it along every line.
     */
    private void clearOfPreview() {
        if (closed || !window.isShowing()) return;
        Rectangle shown = editor.previewBounds();
        if (shown == null) return;
        shown = shown.intersection(editor.getVisibleRect());
        if (shown.isEmpty()) return;
        Point top = shown.getLocation();
        SwingUtilities.convertPointToScreen(top, editor);
        Rectangle text = new Rectangle(top.x, top.y, shown.width, shown.height);
        Rectangle bounds = window.getBounds();
        if (!bounds.intersects(text)) return;
        GraphicsConfiguration screen = editor.getGraphicsConfiguration();
        Rectangle room = screen == null ? new Rectangle(0, 0, Integer.MAX_VALUE, Integer.MAX_VALUE) : screen.getBounds();
        int below = text.y + text.height + CARET_GAP + editor.getLineHeight();
        int above = text.y - bounds.height - CARET_GAP;
        if (below + bounds.height <= room.y + room.height) window.setLocation(bounds.x, below);
        else if (above >= room.y) window.setLocation(bounds.x, above);
    }

    /** At the mouse's x, just under the row that was clicked, so it doesn't cover the words there. */
    private Point atPoint(Point at) {
        int y = at.y + CARET_GAP;
        try {
            Rectangle2D row = editor.modelToView2D(editor.viewToModel2D(at));
            if (row != null) y = (int) (row.getY() + row.getHeight()) + CARET_GAP;
        } catch (BadLocationException e) {
            // Under the mouse, then.
        }
        Point location = new Point(at.x, y);
        SwingUtilities.convertPointToScreen(location, editor);
        return onScreen(location, window.getSize());
    }

    private Point belowCaret() {
        Point location = new Point(0, 0);
        try {
            Rectangle2D caret = editor.modelToView2D(editor.getCaretPosition());
            if (caret != null) {
                location = new Point((int) caret.getX(), (int) (caret.getY() + caret.getHeight()) + CARET_GAP);
            }
        } catch (BadLocationException e) {
            // Top left of the editor, then.
        }
        SwingUtilities.convertPointToScreen(location, editor);
        return onScreen(location, window.getSize());
    }

    /** Moves a window's location so it fits on the screen it's on. */
    private Point onScreen(Point location, Dimension size) {
        GraphicsConfiguration screen = editor.getGraphicsConfiguration();
        if (screen == null) return location;
        Rectangle bounds = screen.getBounds();
        int x = Math.max(bounds.x, Math.min(location.x, bounds.x + bounds.width - size.width));
        int y = Math.max(bounds.y, Math.min(location.y, bounds.y + bounds.height - size.height));
        return new Point(x, y);
    }

    private void roundCorners() {
        if (SystemInfo.isWindows_11_orLater && FlatNativeWindowsLibrary.isLoaded()) {
            long hwnd = FlatNativeWindowsLibrary.getHWND(window);
            FlatNativeWindowsLibrary.setWindowCornerPreference(hwnd, ROUND_SMALL);
        }
    }
}
