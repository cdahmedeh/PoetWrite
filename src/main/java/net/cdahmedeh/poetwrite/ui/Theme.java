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

import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.ui.FlatLineBorder;

import javax.swing.*;
import java.awt.*;

/**
 * Every colour, size and font in the application, plus the look-and-feel
 * setup. The values are carried over from the first PoetWrite.
 *
 * If something on screen needs a colour, it comes from here.
 */
public final class Theme {
    private Theme() {}

    // Window ------------------------------------------------------------------

    public static final int WINDOW_WIDTH = 800;
    public static final int WINDOW_HEIGHT = 1024;

    // Title bar and menus -----------------------------------------------------

    // FlatLaf's title bar is too thin by default.
    public static final Dimension TITLE_BUTTON_SIZE = new Dimension(44, 34);

    // Menu items are too cramped by default. Doesn't change the icon size.
    public static final Insets MENU_ITEM_MARGIN = new Insets(6, 8, 6, 8);

    public static final Color TITLE_BACKGROUND = Color.WHITE;
    public static final Color TITLE_FOREGROUND = new Color(0x5A5A5A);
    public static final Color TITLE_INACTIVE_FOREGROUND = new Color(0x9A9A9A);

    public static final int POPUP_CORNER_RADIUS = 8;

    // Editor ------------------------------------------------------------------

    public static final String EDITOR_FONT_NAME = "Noto Sans";
    public static final int EDITOR_FONT_SIZE = 14;
    public static final float EDITOR_LINE_SPACING = 1.10f;

    public static final Color EDITOR_TEXT = new Color(65, 65, 65);
    public static final Color EDITOR_CURRENT_LINE = new Color(250, 245, 250);
    public static final Color EDITOR_CARET = new Color(80, 80, 80);
    public static final Color EDITOR_PROMPT = new Color(0xB4B4B4);          // the welcome prompt
    public static final Color EDITOR_PROMPT_ACCENT = new Color(0xA599B8);   // its *typing*, *Ctrl+Space*: the lavender of rhyme group A

    // Space around the text. The gutter supplies the gap on the left and the
    // header strip the space on top.
    public static final Insets EDITOR_MARGIN = new Insets(0, 2, 12, 16);

    // The line between the title bar and the editor, and between the gutter
    // and the text.
    public static final Color DIVIDER = new Color(0xDDDDDD);

    // Syntax highlighting -----------------------------------------------------

    public static final Color SYNTAX_PUNCTUATION = new Color(0x856161);
    public static final Color SYNTAX_NOTE = new Color(0x7F8C99);         // [notes], semibold
    public static final Color SYNTAX_ASIDE = new Color(0x5D7A5E);        // (asides)
    public static final Color SYNTAX_BRACKET = new Color(0x9E9E9E);      // the [ ] ( ) themselves

    // Gutter ------------------------------------------------------------------

    public static final Color GUTTER_LINE_NUMBER = new Color(0xE0E0E0);
    public static final Color GUTTER_CURRENT_LINE_NUMBER = new Color(0x909090);
    public static final Color GUTTER_SYLLABLES = new Color(0x8A8A8A);
    public static final Color GUTTER_HEADER = new Color(0x8A8A8A);

    // One colour per rhyme group, cycled after the twelfth.
    public static final Color[] RHYME_COLOURS = {
            new Color(0xA599B8),   // lavender
            new Color(0xB6A78A),   // sand
            new Color(0x759595),   // teal
            new Color(0xB68AA7),   // mauve
            new Color(0x93A377),   // moss
            new Color(0x8295B0),   // slate blue
            new Color(0xB78A8E),   // dusty rose
            new Color(0xAFA679),   // olive gold
            new Color(0x799F8D),   // sea green
            new Color(0xB89989),   // terracotta
            new Color(0xA78EB3),   // plum
            new Color(0x7FA2A9),   // steel cyan
    };

    // Underline under the rhyming letters in the text: how thick, and how
    // far below the baseline.
    public static final float RHYME_UNDERLINE_THICKNESS = 1.5f;
    public static final int RHYME_UNDERLINE_GAP = 3;

    // Hover popups ------------------------------------------------------------

    public static final Color POPUP_BACKGROUND = new Color(0xFFFFFD);    // warm off-white
    public static final Color POPUP_TEXT = new Color(0x3A3A3A);
    public static final Color POPUP_LABEL = new Color(0x9A9A9A);
    public static final Color POPUP_BORDER = new Color(0xD6D2C9);
    public static final Insets POPUP_PADDING = new Insets(6, 10, 6, 10);
    public static final int POPUP_FONT_SIZE = 13;

    // The popup opens this far below the hovered row, as a share of the
    // row's height.
    public static final float POPUP_ROW_GAP = 0.15f;
    // Popup layout: how wide a long value may run before it wraps, and the
    // gap between groups of rows, in pixels.
    public static final int POPUP_VALUE_WIDTH = 260;
    public static final int POPUP_SECTION_GAP = 8;
    public static final int POPUP_LABEL_WIDTH = 80;    // roughly, for text spanning both columns

    // Autocomplete wizard (Ctrl+Space) -------------------------------------------

    public static final int WIZARD_PANE_WIDTH = 160;
    public static final int WIZARD_PANE_HEIGHT = 220;
    public static final int WIZARD_PREVIEW_WIDTH = 280;
    public static final int WIZARD_PREVIEW_VALUE_WIDTH = 135;
    public static final int WIZARD_FONT_SIZE = EDITOR_FONT_SIZE - 2;

    public static final Color WIZARD_BORDER = new Color(0xECECE0);        // one 1px line between boxes
    public static final Color WIZARD_SELECTION = new Color(0xEAEEF2);     // pastel blue
    public static final Color WIZARD_BACKGROUND = Color.WHITE;
    public static final Color WIZARD_FIELD_BACKGROUND = new Color(0xFEFEFE);
    public static final Color WIZARD_TEXT = EDITOR_TEXT;
    public static final Color WIZARD_MUTED_TEXT = new Color(0x8A8A8A);    // slant rhymes
    public static final Color WIZARD_STATUS_TEXT = new Color(150, 150, 150); // "Searching...", "no rhymes found"
    public static final Color WIZARD_DETAIL_TEXT = new Color(0xA0A0A0);   // "2~" after a suggestion

    public static final int WIZARD_ICON_SIZE = 16;
    public static final int WIZARD_ICON_GAP = 6;
    // Full strength: at 16 px on a normal-DPI screen, fainter icons blur.
    public static final float WIZARD_ICON_OPACITY = 1f;

    // How often the "Searching..." dots cycle.
    public static final int WIZARD_DOTS_MS = 350;

    // -------------------------------------------------------------------------

    /**
     * A rhyme group's colour. Based on the letter itself (A = 0, B = 1,
     * AA = 26), so a group keeps its colour when other groups change.
     * Full and slant rhymes share it.
     */
    public static Color rhymeColour(String letter) {
        int index = 0;
        for (int i = 0; i < letter.length(); i++) index = index * 26 + (letter.charAt(i) - 'A' + 1);
        return RHYME_COLOURS[Math.floorMod(index - 1, RHYME_COLOURS.length)];
    }

    public static Font editorFont() {
        return new Font(EDITOR_FONT_NAME, Font.PLAIN, EDITOR_FONT_SIZE);
    }

    /**
     * Sets up FlatLaf and its overrides. Call once, on the Event Dispatch
     * Thread, before creating any window.
     */
    public static void install() {
        FlatLightLaf.setup();

        // Client-drawn title bar, so the menu sits inside it.
        JFrame.setDefaultLookAndFeelDecorated(true);
        JDialog.setDefaultLookAndFeelDecorated(true);

        UIManager.put("TitlePane.buttonSize", TITLE_BUTTON_SIZE);
        UIManager.put("MenuItem.margin", MENU_ITEM_MARGIN);

        UIManager.put("TitlePane.unifiedBackground", true);
        UIManager.put("RootPane.background", TITLE_BACKGROUND);
        UIManager.put("TitlePane.foreground", TITLE_FOREGROUND);
        UIManager.put("TitlePane.embeddedForeground", TITLE_FOREGROUND);
        UIManager.put("TitlePane.inactiveForeground", TITLE_INACTIVE_FOREGROUND);

        // Rounded, heavyweight popups (menus, hover popups) with the native
        // window shadow.
        UIManager.put("Popup.borderCornerRadius", POPUP_CORNER_RADIUS);
        UIManager.put("Popup.forceHeavyWeight", true);

        // Hover popups: Swing's tooltips, restyled.
        UIManager.put("ToolTip.background", POPUP_BACKGROUND);
        UIManager.put("ToolTip.foreground", POPUP_TEXT);
        UIManager.put("ToolTip.border", new FlatLineBorder(POPUP_PADDING, POPUP_BORDER, 1, POPUP_CORNER_RADIUS));
        UIManager.put("ToolTip.font", new Font(EDITOR_FONT_NAME, Font.PLAIN, POPUP_FONT_SIZE));
        // Swing hides a tooltip after 4 seconds even while the pointer stays
        // on it; popups here are for reading, so they stay until it moves away.
        ToolTipManager.sharedInstance().setDismissDelay(Integer.MAX_VALUE);
    }
}
