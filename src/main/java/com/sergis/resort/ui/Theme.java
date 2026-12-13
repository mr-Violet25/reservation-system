package com.sergis.resort.ui;

import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.util.Arrays;
import java.util.List;

/**
 * The console's visual language: lagoon ink, warm paper, burnt coral, and a serif/grotesque
 * type pairing. Every screen inherits it, so tables, fields, dialogs and the shell stay
 * consistent without each panel restating colours.
 *
 * <p>{@link #install()} runs once after the look and feel is set and before any component is
 * created, because Swing reads these defaults at construction time.
 */
public final class Theme {

    /** Primary action and signal colour. */
    public static final Color ACCENT = new Color(0xB7, 0x44, 0x24);
    public static final Color ACCENT_DARK = new Color(0x8E, 0x33, 0x1B);
    public static final Color ACCENT_SOFT = new Color(0xF7, 0xE4, 0xDB);

    /** Secondary signal, used for in-house and settled states. */
    public static final Color SEA = new Color(0x2F, 0x6F, 0x57);
    public static final Color SEA_SOFT = new Color(0xE6, 0xEF, 0xE9);

    /** Workspace paper and the lines between surfaces. */
    public static final Color CANVAS = new Color(0xF4, 0xEE, 0xE2);
    public static final Color SURFACE = new Color(0xFF, 0xFD, 0xF8);
    public static final Color BORDER = new Color(0xDE, 0xD3, 0xC1);
    public static final Color BORDER_SOFT = new Color(0xEA, 0xE1, 0xD2);
    public static final Color HEADER_TINT = new Color(0xF8, 0xF2, 0xE6);

    /** The ink navigation rail. */
    public static final Color SIDEBAR_BG = new Color(0x06, 0x26, 0x22);
    public static final Color SIDEBAR_HOVER = new Color(0x0D, 0x31, 0x2B);
    public static final Color SIDEBAR_ACTIVE = new Color(0x12, 0x3B, 0x33);
    public static final Color SIDEBAR_TEXT = new Color(0xF1, 0xE9, 0xDB);
    public static final Color SIDEBAR_MUTED = new Color(0xA6, 0xBD, 0xB2);
    public static final Color SIDEBAR_LINE = new Color(0x22, 0x4E, 0x45);

    /** Text hierarchy: strong, secondary, and quiet. */
    public static final Color TEXT = new Color(0x1F, 0x2F, 0x29);
    public static final Color MUTED = new Color(0x58, 0x67, 0x5F);
    public static final Color FAINT = new Color(0x8C, 0x9A, 0x92);

    public static final Color DANGER = new Color(0xA9, 0x43, 0x2C);
    /** Unread-count badge on the navigation rail: a clear red against the dark ink. */
    public static final Color NOTIFICATION = new Color(0xCE, 0x2F, 0x24);
    public static final Color SUCCESS = SEA;
    public static final Color AMBER = new Color(0xB4, 0x76, 0x2A);
    public static final Color WEEKEND = new Color(0xFB, 0xF8, 0xF1);

    /** Calendar: warm sage, amber and coral stay colours. */
    public static final Color CAL_CONFIRMED_BG = new Color(0xA9, 0xCD, 0xB5);
    public static final Color CAL_CONFIRMED_LINE = new Color(0x6F, 0x9F, 0x80);
    public static final Color CAL_CONFIRMED_TEXT = new Color(0x24, 0x58, 0x43);
    public static final Color CAL_CHECKIN_BG = new Color(0xE9, 0xB9, 0x89);
    public static final Color CAL_CHECKIN_LINE = new Color(0xC7, 0x8D, 0x58);
    public static final Color CAL_CHECKIN_TEXT = ACCENT_DARK;
    /** Today: a very light coral column tint, with a dusty coral marker. */
    public static final Color CAL_TODAY_BG = new Color(0xF7, 0xE8, 0xE5);
    public static final Color CAL_TODAY_CHIP = new Color(0xDF, 0xA0, 0x9A);
    public static final Color CAL_TODAY_LINE = new Color(0xB9, 0x6D, 0x67);
    public static final Color CAL_WEEKEND_HEADER = new Color(0xFB, 0xF4, 0xE5);

    private static final String FONT_FAMILY = pickFont("Segoe UI", "Dialog");
    private static final String DISPLAY_FAMILY = pickFont("Georgia", "Cambria", "Serif");
    private static final String MONO_FAMILY = pickFont("Consolas", "Menlo", "Monospaced");

    private Theme() {
    }

    /** Installs FlatLaf defaults shared by every screen. Call once, before building UI. */
    public static void install() {
        // Draw the title bar ourselves so the window chrome belongs to the ink rail.
        JFrame.setDefaultLookAndFeelDecorated(true);
        JDialog.setDefaultLookAndFeelDecorated(true);

        Font body = new Font(FONT_FAMILY, Font.PLAIN, 13);
        UIManager.put("defaultFont", body);

        // Window chrome -----------------------------------------------------------
        UIManager.put("MenuBar.background", SIDEBAR_BG);
        UIManager.put("TitlePane.unifiedBackground", false);
        UIManager.put("TitlePane.background", SIDEBAR_BG);
        UIManager.put("TitlePane.inactiveBackground", SIDEBAR_BG);
        UIManager.put("TitlePane.foreground", SIDEBAR_TEXT);
        UIManager.put("TitlePane.inactiveForeground", SIDEBAR_MUTED);
        UIManager.put("TitlePane.buttonBackground", SIDEBAR_BG);
        UIManager.put("TitlePane.buttonHoverBackground", SIDEBAR_HOVER);
        UIManager.put("TitlePane.buttonPressedBackground", SIDEBAR_ACTIVE);
        UIManager.put("TitlePane.buttonForeground", SIDEBAR_TEXT);
        UIManager.put("TitlePane.buttonInactiveForeground", SIDEBAR_MUTED);
        UIManager.put("TitlePane.buttonHoverForeground", Color.WHITE);
        UIManager.put("TitlePane.buttonPressedForeground", Color.WHITE);

        // Surfaces and text -------------------------------------------------------
        UIManager.put("Panel.background", CANVAS);
        UIManager.put("Viewport.background", SURFACE);
        UIManager.put("ScrollPane.background", SURFACE);
        UIManager.put("Label.foreground", TEXT);
        UIManager.put("Label.disabledForeground", FAINT);
        UIManager.put("Panel.foreground", TEXT);

        // Inputs ------------------------------------------------------------------
        UIManager.put("Component.arc", 10);
        UIManager.put("Component.focusWidth", 1);
        UIManager.put("Component.focusColor", ACCENT);
        UIManager.put("Component.borderColor", BORDER);
        UIManager.put("Component.disabledBorderColor", BORDER_SOFT);
        UIManager.put("TextComponent.arc", 8);
        UIManager.put("TextComponent.background", SURFACE);
        UIManager.put("TextComponent.selectionBackground", ACCENT_SOFT);
        UIManager.put("TextComponent.selectionForeground", TEXT);
        UIManager.put("TextField.margin", new Insets(8, 12, 8, 12));
        UIManager.put("PasswordField.margin", new Insets(8, 12, 8, 12));
        UIManager.put("ComboBox.background", SURFACE);
        UIManager.put("ComboBox.buttonBackground", SURFACE);
        UIManager.put("ComboBox.selectionBackground", ACCENT_SOFT);
        UIManager.put("ComboBox.selectionForeground", TEXT);
        UIManager.put("CheckBox.background", SURFACE);

        // Buttons: default = coral primary, everything else = quiet paper ----------
        UIManager.put("Button.arc", 10);
        UIManager.put("Button.margin", new Insets(8, 18, 8, 18));
        UIManager.put("Button.background", SURFACE);
        UIManager.put("Button.foreground", TEXT);
        UIManager.put("Button.hoverBackground", new Color(0xF7, 0xF1, 0xE7));
        UIManager.put("Button.pressedBackground", new Color(0xEE, 0xE4, 0xD4));
        UIManager.put("Button.borderColor", BORDER);
        UIManager.put("Button.default.background", ACCENT);
        UIManager.put("Button.default.foreground", Color.WHITE);
        UIManager.put("Button.default.borderColor", ACCENT_DARK);
        UIManager.put("Button.default.hoverBorderColor", ACCENT_DARK);
        UIManager.put("Button.focusColor", ACCENT);
        UIManager.put("Button.default.focusColor", ACCENT_DARK);
        UIManager.put("Button.default.hoverBackground", ACCENT_DARK);
        UIManager.put("Button.default.pressedBackground", ACCENT_DARK);
        UIManager.put("Button.default.focusedBackground", ACCENT);
        UIManager.put("Component.focusedBorderColor", ACCENT);
        UIManager.put("Button.focusedBorderColor", ACCENT);
        UIManager.put("Button.default.focusedBorderColor", ACCENT_DARK);

        // Tabs --------------------------------------------------------------------
        UIManager.put("TabbedPane.tabHeight", 42);
        UIManager.put("TabbedPane.tabSelectionHeight", 2);
        UIManager.put("TabbedPane.underlineColor", ACCENT);
        UIManager.put("TabbedPane.selectedForeground", ACCENT);
        UIManager.put("TabbedPane.foreground", MUTED);
        UIManager.put("TabbedPane.hoverColor", new Color(0xF7, 0xF1, 0xE7));
        UIManager.put("TabbedPane.showTabSeparators", false);
        UIManager.put("TabbedPane.contentAreaColor", CANVAS);
        UIManager.put("TabbedPane.background", SURFACE);

        // Tables ------------------------------------------------------------------
        UIManager.put("Table.background", SURFACE);
        UIManager.put("Table.alternateRowColor", new Color(0xFB, 0xF8, 0xF1));
        UIManager.put("Table.selectionBackground", ACCENT_SOFT);
        UIManager.put("Table.selectionForeground", TEXT);
        UIManager.put("Table.gridColor", BORDER_SOFT);
        UIManager.put("Table.cellMargins", new Insets(0, 16, 0, 16));
        UIManager.put("Table.showHorizontalLines", true);
        UIManager.put("Table.showVerticalLines", false);
        UIManager.put("Table.rowHeight", 38);
        UIManager.put("TableHeader.background", HEADER_TINT);
        UIManager.put("TableHeader.foreground", MUTED);
        UIManager.put("TableHeader.separatorColor", BORDER);
        UIManager.put("TableHeader.height", 38);
        UIManager.put("TableHeader.font", new Font(FONT_FAMILY, Font.BOLD, 10));
        UIManager.put("TableHeader.cellMargins", new Insets(0, 16, 0, 16));

        // Checkmarks pick up the coral accent instead of the Windows blue.
        UIManager.put("CheckBox.icon.checkmarkColor", ACCENT);
        UIManager.put("CheckBox.icon.selectedBorderColor", ACCENT);
        UIManager.put("CheckBox.icon.focusedBorderColor", ACCENT);
        UIManager.put("CheckBox.icon.hoverBorderColor", ACCENT);
        UIManager.put("RadioButton.icon.checkmarkColor", ACCENT);
        UIManager.put("RadioButton.icon.selectedBorderColor", ACCENT);
        UIManager.put("RadioButton.icon.focusedBorderColor", ACCENT);

        // Structure ---------------------------------------------------------------
        UIManager.put("ScrollBar.width", 10);
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollBar.thumbInsets", new Insets(2, 2, 2, 2));
        UIManager.put("ScrollBar.track", CANVAS);
        UIManager.put("SplitPane.dividerSize", 10);
        UIManager.put("SplitPane.background", CANVAS);
        UIManager.put("SplitPaneDivider.style", "grip");
        UIManager.put("TitledBorder.titleColor", MUTED);
        UIManager.put("TitledBorder.font", new Font(FONT_FAMILY, Font.BOLD, 10));
        UIManager.put("ToolTip.background", SIDEBAR_BG);
        UIManager.put("ToolTip.foreground", SIDEBAR_TEXT);
        UIManager.put("ToolTip.border", BorderFactory.createEmptyBorder(6, 10, 6, 10));
        UIManager.put("OptionPane.messageForeground", TEXT);
        UIManager.put("OptionPane.background", SURFACE);
        UIManager.put("ProgressBar.arc", 8);
        UIManager.put("List.selectionBackground", ACCENT_SOFT);
        UIManager.put("List.selectionForeground", TEXT);
        UIManager.put("PopupMenu.background", SURFACE);
        UIManager.put("PopupMenu.borderColor", BORDER);

        // Menu bar: ink strip on the window frame, paper drop-downs ------------------
        UIManager.put("MenuBar.foreground", SIDEBAR_TEXT);
        UIManager.put("MenuBar.borderColor", SIDEBAR_LINE);
        UIManager.put("MenuBar.selectionBackground", SIDEBAR_HOVER);
        UIManager.put("MenuBar.selectionForeground", Color.WHITE);
        UIManager.put("Menu.background", SIDEBAR_BG);
        UIManager.put("Menu.foreground", SIDEBAR_TEXT);
        UIManager.put("Menu.selectionBackground", SIDEBAR_HOVER);
        UIManager.put("Menu.selectionForeground", Color.WHITE);
        UIManager.put("Menu.acceleratorForeground", SIDEBAR_MUTED);
        UIManager.put("Menu.acceleratorSelectionForeground", Color.WHITE);
        UIManager.put("MenuItem.background", SURFACE);
        UIManager.put("MenuItem.foreground", TEXT);
        UIManager.put("MenuItem.selectionBackground", ACCENT_SOFT);
        UIManager.put("MenuItem.selectionForeground", TEXT);
        UIManager.put("MenuItem.acceleratorForeground", MUTED);
        UIManager.put("MenuItem.acceleratorSelectionForeground", MUTED);
        UIManager.put("MenuItem.borderColor", BORDER_SOFT);
        UIManager.put("MenuItem.selectionBorderColor", ACCENT_SOFT);
    }

    /** Body/UI font. */
    public static Font font(int style, float size) {
        return new Font(FONT_FAMILY, style, Math.round(size));
    }

    /** Editorial display font for page titles, metric values and brand moments. */
    public static Font display(int style, float size) {
        return new Font(DISPLAY_FAMILY, style, Math.round(size));
    }

    /** Tabular font for clocks and reference numbers. */
    public static Font mono(int style, float size) {
        return new Font(MONO_FAMILY, style, Math.round(size));
    }

    private static String pickFont(String... preferences) {
        List<String> installed = Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment()
                .getAvailableFontFamilyNames());
        for (int i = 0; i < preferences.length - 1; i++) {
            if (installed.contains(preferences[i])) {
                return preferences[i];
            }
        }
        return preferences[preferences.length - 1];
    }
}
