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
 * caret, with the native drop shadow and, on Windows 11, rounded corners.
 * Closes when the wizard finishes or is cancelled, or when it loses focus.
 * One at a time.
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
        if (open != null) open.close();
        open = new WizardPopup(editor, flow);
    }

    private WizardPopup(EditorArea editor, Function<Runnable, WizardFlow> flow) {
        this.editor = editor;
        window = new JWindow(SwingUtilities.getWindowAncestor(editor));
        window.setType(Window.Type.POPUP);          // before anything packs the window
        window.setFocusableWindowState(true);

        wizard = new QueryWizard(flow.apply(this::close), this::fit);
        window.add(wizard);
        window.pack();
        roundCorners();
        window.setLocation(belowCaret());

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
        window.pack();
        window.setLocation(onScreen(window.getLocation(), window.getSize()));
    }

    private void close() {
        if (closed) return;
        closed = true;
        wizard.dispose();
        window.dispose();
        if (open == this) open = null;
        editor.requestFocusInWindow();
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
