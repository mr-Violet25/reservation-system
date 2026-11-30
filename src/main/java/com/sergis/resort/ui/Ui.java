package com.sergis.resort.ui;

import com.sergis.resort.service.AccessDeniedException;
import com.sergis.resort.service.BookingException;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Font;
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

    /** {@code ₱1,234.50}, or {@code -₱1,234.50} for a refund so the sign reads first. */
    public static String money(BigDecimal amount) {
        BigDecimal value = (amount == null ? BigDecimal.ZERO : amount)
                .setScale(2, RoundingMode.HALF_UP);
        NumberFormat format = NumberFormat.getNumberInstance(Locale.US);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        String sign = value.signum() < 0 ? "-" : "";
        return sign + "₱" + format.format(value.abs());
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

    public static String dateTime(java.time.LocalDateTime value) {
        return value == null ? ""
                : value.format(DateTimeFormatter.ofPattern("MMM d, yyyy HH:mm"));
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

    /** FlatLaf placeholder text for a search field. */
    public static void placeholder(javax.swing.JTextField field, String text) {
        field.putClientProperty("JTextField.placeholderText", text);
    }

    public static void info(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "Done", JOptionPane.INFORMATION_MESSAGE);
    }

    public static void warn(Component parent, String title, String message) {
        JOptionPane.showMessageDialog(parent, message, title, JOptionPane.WARNING_MESSAGE);
    }

    public static String prompt(Component parent, String message, String title) {
        return JOptionPane.showInputDialog(parent, message, title, JOptionPane.QUESTION_MESSAGE);
    }

    // --- Typography and structure -------------------------------------------------

    public static JLabel pageTitle(String text) {
        JLabel label = new JLabel(text);
        label.setFont(Theme.font(Font.BOLD, 22));
        label.setForeground(Theme.TEXT);
        return label;
    }

    public static JLabel pageSubtitle(String text) {
        JLabel label = new JLabel(text);
        label.setFont(Theme.font(Font.PLAIN, 13));
        label.setForeground(Theme.MUTED);
        return label;
    }

    /** Small, quiet label used above a group of data. */
    public static JLabel sectionLabel(String text) {
        JLabel label = new JLabel(text.toUpperCase(java.util.Locale.ROOT));
        label.setFont(Theme.font(Font.BOLD, 11));
        label.setForeground(Theme.MUTED);
        return label;
    }

    /** Title and optional subtitle on the left, actions on the right. */
    public static JPanel pageHeader(String title, String subtitle, Component actions) {
        JPanel text = new JPanel();
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.setOpaque(false);
        text.add(pageTitle(title));
        if (subtitle != null && !subtitle.isBlank()) {
            text.add(Box.createVerticalStrut(3));
            text.add(pageSubtitle(subtitle));
        }

        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setOpaque(false);
        header.add(text, BorderLayout.WEST);
        if (actions != null) {
            JPanel holder = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 8, 0));
            holder.setOpaque(false);
            holder.add(actions);
            header.add(holder, BorderLayout.EAST);
        }
        return header;
    }

    /** White, rounded surface that groups one piece of content. */
    public static JPanel card(Component content) {
        JPanel card = new JPanel(new BorderLayout());
        card.setBackground(Theme.SURFACE);
        card.putClientProperty("JComponent.roundRect", true);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.BORDER),
                BorderFactory.createEmptyBorder(12, 14, 12, 14)));
        card.add(content, BorderLayout.CENTER);
        return card;
    }

    /** Card with a small section heading above its content. */
    public static JPanel card(JLabel title, Component content) {
        JPanel card = new JPanel(new BorderLayout(0, 10));
        card.setBackground(Theme.SURFACE);
        card.putClientProperty("JComponent.roundRect", true);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.BORDER),
                BorderFactory.createEmptyBorder(12, 14, 12, 14)));
        card.add(title, BorderLayout.NORTH);
        card.add(content, BorderLayout.CENTER);
        return card;
    }

    /** Dialog heading: strong title with a quiet line of context. */
    public static JPanel dialogHeader(String title, String subtitle) {
        JPanel header = new JPanel();
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.setOpaque(false);
        header.setAlignmentX(Component.LEFT_ALIGNMENT);
        header.setBorder(BorderFactory.createEmptyBorder(18, 18, 12, 18));
        JLabel heading = new JLabel(title);
        heading.setFont(Theme.font(Font.BOLD, 18));
        heading.setForeground(Theme.TEXT);
        header.add(heading);
        if (subtitle != null && !subtitle.isBlank()) {
            JLabel caption = new JLabel(subtitle);
            caption.setFont(Theme.font(Font.PLAIN, 12));
            caption.setForeground(Theme.MUTED);
            header.add(Box.createVerticalStrut(3));
            header.add(caption);
        }
        return header;
    }

    /** Compact metric card: a quiet label above one large value. */
    public static JPanel statCard(String label, JLabel value) {
        JPanel body = new JPanel(new BorderLayout(0, 6));
        body.setOpaque(false);
        value.setFont(Theme.font(Font.BOLD, 26));
        value.setForeground(Theme.TEXT);
        body.add(sectionLabel(label), BorderLayout.NORTH);
        body.add(value, BorderLayout.CENTER);
        JPanel card = card(body);
        card.setPreferredSize(new java.awt.Dimension(200, 92));
        return card;
    }

    /** Borderless scroll pane that lets the table sit flat inside a card. */
    public static JScrollPane tableScroll(JTable table) {
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(Theme.SURFACE);
        return scroll;
    }

    public static JButton primary(String text) {
        JButton button = new JButton(text);
        paint(button, Theme.ACCENT, Theme.ACCENT_DARK);
        return button;
    }

    /** Turns an already-wired button into the screen's primary action. */
    public static JButton primary(JButton button) {
        paint(button, Theme.ACCENT, Theme.ACCENT_DARK);
        return button;
    }

    public static JButton danger(JButton button) {
        paint(button, Theme.DANGER, Theme.DANGER.darker());
        return button;
    }

    private static void paint(JButton button, java.awt.Color base, java.awt.Color hover) {
        button.setBackground(base);
        button.setForeground(java.awt.Color.WHITE);
        button.setFont(Theme.font(Font.BOLD, 13));
        button.setOpaque(true);
        button.putClientProperty("JButton.buttonType", "roundRect");
        button.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseEntered(java.awt.event.MouseEvent e) {
                if (button.isEnabled()) {
                    button.setBackground(hover);
                }
            }

            @Override
            public void mouseExited(java.awt.event.MouseEvent e) {
                button.setBackground(base);
            }
        });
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
        renderer.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 14, 0, 14));
        return renderer;
    }

    /** Left padding so text columns never butt against a right-aligned money column. */
    public static javax.swing.table.TableCellRenderer paddedTextRenderer() {
        javax.swing.table.DefaultTableCellRenderer renderer =
                new javax.swing.table.DefaultTableCellRenderer();
        renderer.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 14, 0, 14));
        return renderer;
    }

    /** Common table styling: readable rows and click-to-sort headers. */
    public static void styleTable(javax.swing.JTable table) {
        table.setAutoCreateRowSorter(true);
        table.setRowHeight(34);
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(true);
        table.setIntercellSpacing(new java.awt.Dimension(0, 1));
        table.setFillsViewportHeight(true);
        table.setSelectionBackground(Theme.ACCENT_SOFT);
        table.setSelectionForeground(Theme.TEXT);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setPreferredSize(
                new java.awt.Dimension(0, 36));
        table.getTableHeader().setDefaultRenderer(new javax.swing.table.DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable source, Object value,
                                                           boolean selected, boolean focused,
                                                           int row, int column) {
                super.getTableCellRendererComponent(source, value, selected, focused, row, column);
                int modelColumn = source.convertColumnIndexToModel(column);
                Class<?> type = source.getModel().getColumnClass(modelColumn);
                boolean numeric = Number.class.isAssignableFrom(type);
                setHorizontalAlignment(numeric
                        ? javax.swing.SwingConstants.RIGHT : javax.swing.SwingConstants.LEFT);
                setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 14));
                setFont(Theme.font(Font.BOLD, 11));
                setForeground(Theme.MUTED);
                setBackground(Theme.HEADER_TINT);
                return this;
            }
        });
    }

    private static Throwable unwrap(Throwable error) {
        if (error instanceof java.util.concurrent.ExecutionException && error.getCause() != null) {
            return error.getCause();
        }
        return error;
    }
}
