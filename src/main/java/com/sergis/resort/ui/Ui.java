package com.sergis.resort.ui;

import com.sergis.resort.service.AccessDeniedException;
import com.sergis.resort.service.BookingException;

import javax.swing.JOptionPane;
import java.awt.Component;
import java.awt.Cursor;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Formatting and message helpers so every screen shows money, dates and errors the same way. */
public final class Ui {

    public static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("MMM d, yyyy");
    private static final Logger LOG = Logger.getLogger(Ui.class.getName());

    private Ui() {
    }

    /** {@code ₱1,234.50}. */
    public static String money(BigDecimal amount) {
        BigDecimal value = amount == null ? BigDecimal.ZERO : amount;
        NumberFormat format = NumberFormat.getNumberInstance(Locale.US);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return "₱" + format.format(value.setScale(2, RoundingMode.HALF_UP));
    }

    /** Parses user input, tolerating the peso sign, spaces and thousands separators. */
    public static BigDecimal parseMoney(String text) {
        String clean = text == null ? "" : text.replace("₱", "").replace(",", "").trim();
        if (clean.isEmpty()) {
            return BigDecimal.ZERO;
        }
        return new BigDecimal(clean).setScale(2, RoundingMode.HALF_UP);
    }

    public static String date(LocalDate value) {
        return value == null ? "" : DATE_FORMAT.format(value);
    }

    public static void showError(Component parent, Throwable error) {
        Throwable cause = unwrap(error);
        if (cause instanceof BookingException || cause instanceof AccessDeniedException) {
            JOptionPane.showMessageDialog(parent, cause.getMessage(), "Please check",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        LOG.log(Level.SEVERE, "Unexpected error", cause);
        JOptionPane.showMessageDialog(parent,
                "Something went wrong. Please try again, and tell your administrator if it keeps happening.",
                "Unexpected error", JOptionPane.ERROR_MESSAGE);
    }

    public static void showStartupError(Throwable error) {
        Throwable cause = unwrap(error);
        LOG.log(Level.SEVERE, "Could not start the application", cause);
        JOptionPane.showMessageDialog(null,
                cause.getMessage() == null ? cause.toString() : cause.getMessage(),
                "Cannot start", JOptionPane.ERROR_MESSAGE);
    }

    public static boolean confirm(Component parent, String message, String title) {
        return JOptionPane.showConfirmDialog(parent, message, title, JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION;
    }

    public static void info(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "Done", JOptionPane.INFORMATION_MESSAGE);
    }

    public static String prompt(Component parent, String message, String title) {
        return JOptionPane.showInputDialog(parent, message, title, JOptionPane.QUESTION_MESSAGE);
    }

    /** Escape closes a dialog without saving, as users expect from every window. */
    public static void installEscape(javax.swing.JDialog dialog) {
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
                javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0),
                javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    public static void setWaiting(Component component, boolean waiting) {
        component.setCursor(Cursor.getPredefinedCursor(waiting ? Cursor.WAIT_CURSOR : Cursor.DEFAULT_CURSOR));
        component.setEnabled(!waiting);
    }

    /** Right-aligned renderer that prints a {@link BigDecimal} as peso. */
    public static javax.swing.table.TableCellRenderer moneyRenderer() {
        javax.swing.table.DefaultTableCellRenderer renderer =
                new javax.swing.table.DefaultTableCellRenderer() {
                    @Override
                    protected void setValue(Object value) {
                        setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
                        setText(value instanceof BigDecimal amount ? money(amount) : "");
                    }
                };
        renderer.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 10, 0, 10));
        return renderer;
    }

    /** Left padding so text columns never butt against a right-aligned money column. */
    public static javax.swing.table.TableCellRenderer paddedTextRenderer() {
        javax.swing.table.DefaultTableCellRenderer renderer =
                new javax.swing.table.DefaultTableCellRenderer();
        renderer.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 10, 0, 10));
        return renderer;
    }

    /** Common table styling: readable rows and click-to-sort headers. */
    public static void styleTable(javax.swing.JTable table) {
        table.setAutoCreateRowSorter(true);
        table.setRowHeight(Math.max(24, table.getRowHeight() + 6));
        table.setShowVerticalLines(false);
        table.getTableHeader().setReorderingAllowed(false);
    }

    private static Throwable unwrap(Throwable error) {
        if (error instanceof java.util.concurrent.ExecutionException && error.getCause() != null) {
            return error.getCause();
        }
        return error;
    }
}
