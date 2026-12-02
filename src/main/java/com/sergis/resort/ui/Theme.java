package com.sergis.resort.ui;

import javax.swing.BorderFactory;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.util.Arrays;

/**
 * One place for the visual language: a calm teal accent on cool slate neutrals, a readable
 * type scale, and FlatLaf defaults that make every table, field and button match.
 *
 * <p>{@link #install()} runs once after the look and feel is set, before any screen is
 * created, because Swing reads these defaults when a component is constructed.
 */
public final class Theme {

    /** Primary action and selection colour. */
    public static final Color ACCENT = new Color(0x0D, 0x94, 0x88);
    public static final Color ACCENT_DARK = new Color(0x0F, 0x76, 0x6E);
    public static final Color ACCENT_SOFT = new Color(0xCC, 0xFB, 0xF1);

    /** App background, card surface, and the lines between them. */
    public static final Color CANVAS = new Color(0xF4, 0xEF, 0xE6);
    public static final Color SURFACE = new Color(0xFF, 0xFD, 0xF9);
    public static final Color BORDER = new Color(0xD9, 0xCF, 0xBF);
    public static final Color HEADER_TINT = new Color(0xF7, 0xF1, 0xE7);

    /** Sidebar (dark) palette. */
    public static final Color SIDEBAR_BG = new Color(0x1E, 0x29, 0x3B);
    public static final Color SIDEBAR_HOVER = new Color(0x33, 0x41, 0x55);
    public static final Color SIDEBAR_ACTIVE = new Color(0x33, 0x41, 0x55);
    public static final Color SIDEBAR_TEXT = new Color(0xE2, 0xE8, 0xF0);
    public static final Color SIDEBAR_MUTED = new Color(0x94, 0xA3, 0xB8);

    /** Text hierarchy: strong, secondary, and quiet. */
    public static final Color TEXT = new Color(0x0F, 0x17, 0x2A);
    public static final Color MUTED = new Color(0x64, 0x74, 0x8B);
    public static final Color FAINT = new Color(0x94, 0xA3, 0xB8);

    public static final Color DANGER = new Color(0xDC, 0x26, 0x26);
    public static final Color SUCCESS = new Color(0x16, 0xA3, 0x4A);
    public static final Color AMBER = new Color(0xD9, 0x77, 0x06);
    public static final Color WEEKEND = new Color(0xFA, 0xFB, 0xFC);

    /** Calendar: soft stay bars that read as one continuous reservation across days. */
    public static final Color CAL_CONFIRMED_BG = new Color(0xCC, 0xFB, 0xF1);
    public static final Color CAL_CONFIRMED_LINE = new Color(0x5E, 0xE0, 0xCF);
    public static final Color CAL_CONFIRMED_TEXT = ACCENT_DARK;
    public static final Color CAL_CHECKIN_BG = new Color(0xDC, 0xFC, 0xE7);
    public static final Color CAL_CHECKIN_LINE = new Color(0x86, 0xEF, 0xAC);
    public static final Color CAL_CHECKIN_TEXT = new Color(0x15, 0x80, 0x3D);
    public static final Color CAL_TODAY_TINT = new Color(0xF0, 0xFD, 0xFA);
    public static final Color CAL_WEEKEND_HEADER = new Color(0xFF, 0xFB, 0xEB);

    private static final String FONT_FAMILY = pickFont();

    private Theme() {
    }

    public static void install() {
        Font body = new Font(FONT_FAMILY, Font.PLAIN, 13);
        UIManager.put("defaultFont", body);

        UIManager.put("Panel.background", CANVAS);
        UIManager.put("Viewport.background", SURFACE);
        UIManager.put("Label.foreground", TEXT);
        UIManager.put("Label.disabledForeground", FAINT);

        // Inputs -----------------------------------------------------------------
        UIManager.put("Component.arc", 12);
        UIManager.put("Component.focusWidth", 1);
        UIManager.put("Component.focusColor", ACCENT);
        UIManager.put("Component.borderColor", BORDER);
        UIManager.put("Component.disabledBorderColor", BORDER);
        UIManager.put("TextComponent.arc", 8);
        UIManager.put("TextComponent.background", SURFACE);
        UIManager.put("TextField.margin", new Insets(7, 12, 7, 12));
        UIManager.put("PasswordField.margin", new Insets(7, 12, 7, 12));
        UIManager.put("ComboBox.background", SURFACE);
        UIManager.put("ComboBox.buttonBackground", SURFACE);

        // Buttons: default = primary, everything else = quiet outline -------------
        UIManager.put("Button.arc", 8);
        UIManager.put("Button.margin", new Insets(7, 16, 7, 16));
        UIManager.put("Button.background", SURFACE);
        UIManager.put("Button.foreground", TEXT);
        UIManager.put("Button.hoverBackground", new Color(0xF1, 0xF5, 0xF9));
        UIManager.put("Button.pressedBackground", new Color(0xE2, 0xE8, 0xF0));
        UIManager.put("Button.borderColor", BORDER);
        UIManager.put("Button.default.background", ACCENT);
        UIManager.put("Button.default.foreground", Color.WHITE);
        UIManager.put("Button.default.hoverBackground", ACCENT_DARK);
        UIManager.put("Button.default.pressedBackground", ACCENT_DARK);
        UIManager.put("Button.default.focusedBackground", ACCENT);

        // Tabs -------------------------------------------------------------------
        UIManager.put("TabbedPane.tabHeight", 40);
        UIManager.put("TabbedPane.tabSelectionHeight", 2);
        UIManager.put("TabbedPane.underlineColor", ACCENT);
        UIManager.put("TabbedPane.selectedForeground", ACCENT);
        UIManager.put("TabbedPane.foreground", MUTED);
        UIManager.put("TabbedPane.hoverColor", new Color(0xF1, 0xF5, 0xF9));
        UIManager.put("TabbedPane.showTabSeparators", false);
        UIManager.put("TabbedPane.contentAreaColor", CANVAS);
        UIManager.put("TabbedPane.background", SURFACE);

        // Tables -----------------------------------------------------------------
        UIManager.put("Table.background", SURFACE);
        UIManager.put("Table.alternateRowColor", new Color(0xF8, 0xFA, 0xFC));
        UIManager.put("Table.selectionBackground", ACCENT_SOFT);
        UIManager.put("Table.selectionForeground", TEXT);
        UIManager.put("Table.gridColor", new Color(0xEE, 0xF2, 0xF5));
        UIManager.put("Table.showHorizontalLines", true);
        UIManager.put("Table.showVerticalLines", false);
        UIManager.put("Table.rowHeight", 36);
        UIManager.put("TableHeader.background", HEADER_TINT);
        UIManager.put("TableHeader.foreground", MUTED);
        UIManager.put("TableHeader.separatorColor", BORDER);
        UIManager.put("TableHeader.height", 38);
        UIManager.put("TableHeader.font", new Font(FONT_FAMILY, Font.BOLD, 11));
        UIManager.put("TableHeader.cellMargins", new Insets(0, 12, 0, 12));

        // Structure --------------------------------------------------------------
        UIManager.put("ScrollBar.width", 10);
        UIManager.put("ScrollBar.thumbArc", 8);
        UIManager.put("ScrollBar.thumbInsets", new Insets(2, 2, 2, 2));
        UIManager.put("ScrollBar.track", CANVAS);
        UIManager.put("SplitPane.dividerSize", 8);
        UIManager.put("SplitPane.background", CANVAS);
        UIManager.put("SplitPaneDivider.style", "grip");
        UIManager.put("TitledBorder.titleColor", MUTED);
        UIManager.put("TitledBorder.font", new Font(FONT_FAMILY, Font.BOLD, 11));
        UIManager.put("ToolTip.background", TEXT);
        UIManager.put("ToolTip.foreground", Color.WHITE);
        UIManager.put("ToolTip.border", BorderFactory.createEmptyBorder(6, 10, 6, 10));
        UIManager.put("OptionPane.messageForeground", TEXT);
        UIManager.put("OptionPane.background", SURFACE);
        UIManager.put("ProgressBar.arc", 8);
    }

    public static Font font(int style, float size) {
        return new Font(FONT_FAMILY, style, Math.round(size));
    }

    private static String pickFont() {
        String[] installed = GraphicsEnvironment.getLocalGraphicsEnvironment()
                .getAvailableFontFamilyNames();
        return Arrays.asList(installed).contains("Segoe UI") ? "Segoe UI" : "Dialog";
    }
}
