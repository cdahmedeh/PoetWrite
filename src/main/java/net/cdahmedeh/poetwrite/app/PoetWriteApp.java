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

package net.cdahmedeh.poetwrite.app;

import net.cdahmedeh.poetwrite.ui.MainWindow;
import net.cdahmedeh.poetwrite.ui.Theme;

import javax.swing.*;
import java.nio.file.Path;

/**
 * Starts PoetWrite.
 *
 * Usage: poetwrite [file]
 * With a file argument, that file is opened on start-up.
 */
public final class PoetWriteApp {
    private PoetWriteApp() {}

    public static void main(String[] args) {
        // On Windows, don't paint a window's background before Swing paints
        // it: a popup resizing while results stream in would blink.
        System.setProperty("sun.awt.noerasebackground", "true");

        // All Swing work happens on the Event Dispatch Thread, start-up too.
        SwingUtilities.invokeLater(() -> {
            Theme.install();

            MainWindow window = new MainWindow();
            if (args.length > 0) {
                window.open(Path.of(args[0]));
            }
            window.show();
        });
    }
}
