package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.datatransfer.StringSelection;

/**
 * Product identity, version, live database status and the support details — the window a
 * manager is asked to read out when they call for help.
 */
public final class AboutDialog extends JDialog {

    private final Services services;
    private final User user;
    private final JLabel databaseLabel = valueLabel("Checking the database…");
    private final JLabel termsLabel = valueLabel("Version " + AppInfo.TERMS_VERSION);

    private AboutDialog(Window owner, Services services, User user) {
        super(owner, "About " + AppInfo.PRODUCT, ModalityType.APPLICATION_MODAL);
        this.services = services;
        this.user = user;
        setIconImage(Brand.appIcon());
        getContentPane().setBackground(Theme.SURFACE);
        setLayout(new BorderLayout());
        setResizable(false);

        add(buildHeader(), BorderLayout.NORTH);
        add(buildBody(), BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);

        Ui.installEscape(this);
        pack();
        setLocationRelativeTo(owner);
        loadDatabase();
        loadTerms();
        SwingUtilities.invokeLater(() -> {
            JButton close = getRootPane().getDefaultButton();
            if (close != null) {
                close.requestFocusInWindow();
            }
        });
    }

    public static void open(Component parent, Services services, User user) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        new AboutDialog(owner, services, user).setVisible(true);
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(14, 0));
        header.setBackground(Theme.SURFACE);
        header.setBorder(BorderFactory.createEmptyBorder(24, 26, 18, 26));

        JLabel mark = new JLabel(Brand.mark(44));
        mark.setAlignmentY(Component.TOP_ALIGNMENT);

        JPanel names = new JPanel();
        names.setLayout(new BoxLayout(names, BoxLayout.Y_AXIS));
        names.setOpaque(false);
        JLabel name = new JLabel(AppInfo.PRODUCT);
        name.setFont(Theme.display(Font.PLAIN, 26));
        name.setForeground(Theme.TEXT);
        name.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel edition = new JLabel(AppInfo.EDITION.toUpperCase(java.util.Locale.ROOT));
        edition.setFont(Theme.font(Font.BOLD, 9));
        edition.setForeground(Theme.ACCENT);
        edition.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel version = new JLabel("Version " + AppInfo.VERSION + "  ·  " + AppInfo.RELEASE);
        version.setFont(Theme.font(Font.PLAIN, 12));
        version.setForeground(Theme.MUTED);
        version.setAlignmentX(Component.LEFT_ALIGNMENT);

        names.add(name);
        names.add(Box.createVerticalStrut(5));
        names.add(edition);
        names.add(Box.createVerticalStrut(9));
        names.add(version);

        header.add(mark, BorderLayout.WEST);
        header.add(names, BorderLayout.CENTER);
        return header;
    }

    private JPanel buildBody() {
        JPanel rows = new JPanel();
        rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
        rows.setOpaque(false);
        rows.setBorder(BorderFactory.createEmptyBorder(0, 26, 8, 26));

        rows.add(row("DATABASE", databaseLabel));
        rows.add(row("SIGNED IN", valueLabel(user.fullName() + "  ·  "
                + UserDialog.roleLabel(user.role()))));
        rows.add(row("TERMS OF USE", termsLabel));
        rows.add(row("LOGS", valueLabel(AppInfo.logFolder().toString())));
        rows.add(row("PUBLISHER", valueLabel("<html>" + AppInfo.PUBLISHER + "<br>"
                + AppInfo.ADDRESS + "</html>")));

        JLabel note = new JLabel("<html>Runs against the resort's own MySQL database on this "
                + "machine or the<br>local network. Reservation data is not sent to a cloud "
                + "service.</html>");
        note.setFont(Theme.font(Font.PLAIN, 11));
        note.setForeground(Theme.FAINT);
        note.setBorder(BorderFactory.createEmptyBorder(14, 26, 18, 26));

        JPanel body = new JPanel(new BorderLayout());
        body.setOpaque(false);
        body.add(rows, BorderLayout.CENTER);
        body.add(note, BorderLayout.SOUTH);
        return body;
    }

    private JPanel buildFooter() {
        JButton diagnostics = new JButton("Copy diagnostics");
        diagnostics.addActionListener(e -> copyDiagnostics());
        JButton terms = new JButton("Terms of use");
        terms.addActionListener(e -> LegalDialog.open(this, "Terms of use",
                "Version " + AppInfo.TERMS_VERSION + " · " + AppInfo.RELEASE, AppInfo.TERMS_TEXT));
        JButton privacy = new JButton("Privacy notice");
        privacy.addActionListener(e -> LegalDialog.open(this, "Privacy notice",
                "Version " + AppInfo.TERMS_VERSION + " · " + AppInfo.RELEASE, AppInfo.PRIVACY_TEXT));
        JButton close = Ui.primary("Close");
        close.addActionListener(e -> dispose());

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        footer.setBackground(Theme.SURFACE);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.BORDER_SOFT),
                BorderFactory.createEmptyBorder(14, 22, 16, 22)));
        footer.add(diagnostics);
        footer.add(terms);
        footer.add(privacy);
        footer.add(close);
        getRootPane().setDefaultButton(close);
        return footer;
    }

    private static JPanel row(String label, JLabel value) {
        JPanel row = new JPanel();
        row.setLayout(new BoxLayout(row, BoxLayout.Y_AXIS));
        row.setOpaque(false);
        row.setBorder(BorderFactory.createEmptyBorder(0, 0, 14, 0));
        JLabel caption = Ui.sectionLabel(label);
        caption.setAlignmentX(Component.LEFT_ALIGNMENT);
        value.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.add(caption);
        row.add(Box.createVerticalStrut(5));
        row.add(value);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
        return row;
    }

    private static JLabel valueLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(Theme.font(Font.PLAIN, 13));
        label.setForeground(Theme.TEXT);
        return label;
    }

    private void loadDatabase() {
        Async.runQuietly(() -> services.database().withConnection(connection ->
                AppInfo.databaseLabel(connection.getMetaData().getDatabaseProductName(),
                        connection.getMetaData().getDatabaseProductVersion())),
                status -> databaseLabel.setText(status + "  ·  connected"),
                error -> {
                    databaseLabel.setForeground(Theme.DANGER);
                    databaseLabel.setText("Unavailable — check that MySQL is running");
                });
    }

    private void loadTerms() {
        Async.runQuietly(() -> services.terms().acceptedAt(user, AppInfo.TERMS_VERSION),
                accepted -> termsLabel.setText("Version " + AppInfo.TERMS_VERSION
                        + accepted.map(at -> "  ·  accepted " + Ui.dateTime(at))
                                .orElse("  ·  not accepted yet")),
                error -> termsLabel.setText("Version " + AppInfo.TERMS_VERSION
                        + "  ·  acceptance could not be read"));
    }

    private void copyDiagnostics() {
        String status = databaseLabel.getText();
        String report = String.join(System.lineSeparator(),
                AppInfo.PRODUCT + " — " + AppInfo.EDITION,
                "Version: " + AppInfo.VERSION + " (" + AppInfo.RELEASE + ")",
                "Terms version: " + AppInfo.TERMS_VERSION,
                "Database: " + status,
                "Signed in: " + user.fullName() + " (" + UserDialog.roleLabel(user.role()) + ")",
                "Logs: " + AppInfo.logFolder(),
                "Java: " + System.getProperty("java.version")
                        + " (" + System.getProperty("java.vendor") + ")",
                "Operating system: " + System.getProperty("os.name")
                        + " " + System.getProperty("os.version"),
                "Support: " + AppInfo.SUPPORT_EMAIL + " · " + AppInfo.SUPPORT_PHONE);
        Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(report), null);
        Ui.info(this, "Diagnostics copied. Paste them into your message to support.");
    }
}
