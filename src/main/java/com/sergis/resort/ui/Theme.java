package com.sergis.resort.ui;

import javax.swing.BorderFactory;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.util.Arrays;

/**
 * One place for the visual language: a calm sea-teal accent on warm neutrals, a readable
 * type scale, and FlatLaf defaults that make every table, field and button match.
 *
 * <p>{@link #install()} runs once after the look and feel is set, before any screen is
 * created, because Swing reads these defaults when a component is constructed.
 */
public final class Theme {

    /** Primary action and selection colour. */
    public static final Color ACCENT = new Color(0x0F, 0x76, 0x6E);
    public static final Color ACCENT_DARK = new Color(0x0B, 0x5C, 0x56);
    public static final Color ACCENT_SOFT = new Color(0xE4, 0xF2, 0xEF);

    /** App background, card surface, and the lines between them. */
    public static final Color CANVAS = new Color(0xF4, 0xEF, 0xE6);
    public static final Color SURFACE = new Color(0xFF, 0xFD, 0xF9);
    public static final Color BORDER = new Color(0xD9, 0xCF, 0xBF);
    public static final Color HEADER_TINT = new Color(0xF7, 0xF1, 0xE7);

    /** Text hierarchy: strong, secondary, and quiet. */
    public static final Color TEXT = new Color(0x1B, 0x2B, 0x30);
    public static final Color MUTED = new Color(0x66, 0x76, 0x7C);
    public static final Color FAINT = new Color(0x93, 0xA1, 0xA6);

    public static final Color DANGER = new Color(0xB4, 0x23, 0x18);
    public static final Color SUCCESS = new Color(0x1B, 0x7F, 0x4B);
    public static final Color AMBER = new Color(0xB4, 0x53, 0x09);
    public static final Color WEEKEND = new Color(0xFA, 0xFB, 0xFC);

    /** Calendar: soft stay bars that read as one continuous reservation across days. */
    public static final Color CAL_CONFIRMED_BG = new Color(0xE2, 0xF1, 0xED);
    public static final Color CAL_CONFIRMED_LINE = new Color(0x7F, 0xBF, 0xB4);
    public static final Color CAL_CONFIRMED_TEXT = ACCENT_DARK;
    public static final Color CAL_CHECKIN_BG = new Color(0xE3, 0xF5, 0xE9);
    public static final Color CAL_CHECKIN_LINE = new Color(0x8B, 0xC9, 0xA6);
    public static final Color CAL_CHECKIN_TEXT = new Color(0x12, 0x63, 0x3A);
    public static final Color CAL_TODAY_TINT = new Color(0xF0, 0xF7, 0xF6);
    public static final Color CAL_WEEKEND_HEADER = new Color(0xFB, 0xF7, 0xEF);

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
        UIManager.put("Component.arc", 10);
        UIManager.put("Component.focusWidth", 1);
        UIManager.put("Component.focusColor", ACCENT);
        UIManager.put("Component.borderColor", BORDER);
        UIManager.put("Component.disabledBorderColor", BORDER);
        UIManager.put("TextComponent.arc", 8);
        UIManager.put("TextComponent.background", SURFACE);
        UIManager.put("TextField.margin", new Insets(6, 10, 6, 10));
        UIManager.put("PasswordField.margin", new Insets(6, 10, 6, 10));
        UIManager.put("ComboBox.background", SURFACE);
        UIManager.put("ComboBox.buttonBackground", SURFACE);

        // Buttons: default = primary, everything else = quiet outline -------------
        UIManager.put("Button.arc", 10);
        UIManager.put("Button.margin", new Insets(6, 15, 6, 15));
        UIManager.put("Button.background", SURFACE);
        UIManager.put("Button.foreground", TEXT);
        UIManager.put("Button.hoverBackground", new Color(0xEC, 0xF2, 0xF2));
        UIManager.put("Button.pressedBackground", new Color(0xE0, 0xEA, 0xEA));
        UIManager.put("Button.borderColor", BORDER);
        UIManager.put("Button.default.background", ACCENT);
        UIManager.put("Button.default.foreground", Color.WHITE);
        UIManager.put("Button.default.hoverBackground", ACCENT_DARK);
        UIManager.put("Button.default.pressedBackground", ACCENT_DARK);
        UIManager.put("Button.default.focusedBackground", ACCENT);

        // Tabs -------------------------------------------------------------------
        UIManager.put("TabbedPane.tabHeight", 42);
        UIManager.put("TabbedPane.tabSelectionHeight", 3);
        UIManager.put("TabbedPane.underlineColor", ACCENT);
        UIManager.put("TabbedPane.selectedForeground", ACCENT);
        UIManager.put("TabbedPane.foreground", MUTED);
        UIManager.put("TabbedPane.hoverColor", new Color(0xEC, 0xF2, 0xF2));
        UIManager.put("TabbedPane.showTabSeparators", false);
        UIManager.put("TabbedPane.contentAreaColor", CANVAS);
        UIManager.put("TabbedPane.background", SURFACE);

        // Tables -----------------------------------------------------------------
        UIManager.put("Table.background", SURFACE);
        UIManager.put("Table.alternateRowColor", new Color(0xFA, 0xFC, 0xFC));
        UIManager.put("Table.selectionBackground", ACCENT_SOFT);
        UIManager.put("Table.selectionForeground", TEXT);
        UIManager.put("Table.gridColor", new Color(0xEE, 0xF2, 0xF3));
        UIManager.put("Table.showHorizontalLines", true);
        UIManager.put("Table.showVerticalLines", false);
        UIManager.put("Table.rowHeight", 34);
        UIManager.put("TableHeader.background", HEADER_TINT);
        UIManager.put("TableHeader.foreground", MUTED);
        UIManager.put("TableHeader.separatorColor", BORDER);
        UIManager.put("TableHeader.height", 36);
        UIManager.put("TableHeader.font", new Font(FONT_FAMILY, Font.BOLD, 11));
        UIManager.put("TableHeader.cellMargins", new Insets(0, 10, 0, 10));

        // Structure --------------------------------------------------------------
        UIManager.put("ScrollBar.width", 12);
        UIManager.put("ScrollBar.thumbArc", 8);
        UIManager.put("ScrollBar.thumbInsets", new Insets(2, 2, 2, 2));
        UIManager.put("ScrollBar.track", CANVAS);
        UIManager.put("SplitPane.dividerSize", 10);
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
