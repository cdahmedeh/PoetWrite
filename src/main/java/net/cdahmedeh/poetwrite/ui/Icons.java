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

import javax.swing.*;
import java.awt.*;
import java.net.URL;

/**
 * The icons in src/main/resources/icons.
 */
public final class Icons {
    private Icons() {}

    public static Icon poemMenu() { return svg("poem.svg"); }
    public static Icon newPoem()  { return svg("new.svg"); }
    public static Icon ai()       { return svg("ai.svg"); }
    public static Icon preferences() { return svg("preferences.svg"); }

    /** For the column of categories in the preferences. */
    public static Icon aiLarge() {
        return new FlatSVGIcon("icons/ai.svg", Theme.PREFS_ICON_SIZE, Theme.PREFS_ICON_SIZE);
    }
    public static Icon open()     { return svg("open.svg"); }
    public static Icon save()     { return svg("save.svg"); }
    public static Icon saveAs()   { return svg("save-as.svg"); }
    public static Icon exit()     { return svg("exit.svg"); }

    public static Image appIcon() {
        URL url = Icons.class.getResource("/icons/appicon.png");
        return new ImageIcon(url).getImage();
    }

    private static Icon svg(String name) {
        return new FlatSVGIcon("icons/" + name);
    }
}
