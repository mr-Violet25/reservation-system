package com.sergis.resort.ui;

import com.github.lgooddatepicker.components.TimePicker;
import com.github.lgooddatepicker.components.TimePickerSettings;
import com.sergis.resort.Services;
import com.sergis.resort.model.User;
import com.sergis.resort.service.SystemSettings;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Manager settings: the money rules, the website's cancellation window, the idle lock-out and
 * the calendar feed secret. Values apply to new quotes and bookings; already-sold stays keep
 * the price they were sold at.
 */
public final class SettingsPanel extends JPanel implements Refreshable {

    private final Services services;
    private final User actor;

    private final JSpinner taxSpin = percentSpinner();
    private final JSpinner serviceChargeSpin = percentSpinner();
    private final JSpinner discountSpin = new JSpinner(new SpinnerNumberModel(10, 0, 100, 1));
    private final JSpinner cancelSpin = new JSpinner(new SpinnerNumberModel(24, 0, 720, 1));
    private final JSpinner idleSpin = new JSpinner(new SpinnerNumberModel(10, 0, 240, 1));
    private final TimePicker checkInTimePicker = timePicker();
    private final TimePicker checkOutTimePicker = timePicker();
    private final JTextField tokenField = new JTextField();
    private String currentToken = "";
    private final JLabel backupLabel = Ui.pageSubtitle("Checking backups…");
    private final JLabel termsLabel = new JLabel("Checking…");
    private final JLabel logsFolderLabel = new JLabel();
    private final JButton saveButton = Ui.primary("Save settings");

    public SettingsPanel(Services services, User actor) {
        this.services = services;
        this.actor = actor;
        setLayout(new BorderLayout(0, 18));
        setBorder(BorderFactory.createEmptyBorder(22, 26, 22, 26));
        setOpaque(false);

        add(buildHeader(), BorderLayout.NORTH);

        JPanel body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setOpaque(false);
        body.add(Ui.card(moneyCard()));
        body.add(Box.createVerticalStrut(14));
        body.add(Ui.card(websiteCard()));
        body.add(Box.createVerticalStrut(14));
        body.add(Ui.card(applicationCard()));
        JScrollPane scroll = new JScrollPane(body);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        add(scroll, BorderLayout.CENTER);

        saveButton.addActionListener(e -> save());
        load();
    }

    private JPanel buildHeader() {
        JPanel heading = new JPanel();
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
        heading.setOpaque(false);
        JLabel overline = new JLabel("MANAGEMENT");
        overline.setFont(Theme.font(Font.BOLD, 9));
        overline.setForeground(Theme.ACCENT);
        overline.setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 0));
        overline.setAlignmentX(Component.LEFT_ALIGNMENT);
        heading.add(overline);
        heading.add(Box.createVerticalStrut(7));
        JLabel title = Ui.pageTitle("Settings");
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        heading.add(title);
        heading.add(Box.createVerticalStrut(7));
        JLabel subtitle = Ui.pageSubtitle(
                "Money rules, the online booking window and this screen's safety net.");
        subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        heading.add(subtitle);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(saveButton);

        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setOpaque(false);
        header.add(heading, BorderLayout.WEST);
        header.add(actions, BorderLayout.EAST);
        return header;
    }

    private JPanel moneyCard() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        int row = 0;
        row = addRow(form, row, "Tax on the total", taxSpin,
                "Added after the discount and service charge. Keep 0 unless the resort is VAT-registered.");
        row = addRow(form, row, "Service charge", serviceChargeSpin,
                "Shown separately from room revenue. Keep 0 if the resort does not charge one.");
        addRow(form, row, "Front desk discount limit", discountSpin,
                "The most a Front Desk user may take off; Managers are not capped.");

        JPanel card = new JPanel(new BorderLayout(0, 12));
        card.setOpaque(false);
        card.add(Ui.sectionLabel("MONEY"), BorderLayout.NORTH);
        card.add(form, BorderLayout.CENTER);
        return card;
    }

    private JPanel websiteCard() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        int row = 0;
        row = addRow(form, row, "Standard check-in time", checkInTimePicker,
                "Offered on every new booking and used by the website for its availability "
                        + "check and cancellation cutoff.");
        row = addRow(form, row, "Standard check-out time", checkOutTimePicker,
                "The time a stay is expected to end. Pricing still counts whole nights.");
        row = addRow(form, row, "Online cancellation window", cancelSpin,
                "Hours before check-in a guest may still cancel on the website. 0 closes online cancellation.");
        row = addRow(form, row, "Lock this screen after", idleSpin,
                "Minutes without activity before returning to sign-in. 0 disables. Applies from the next launch.");

        JPanel tokenRow = new JPanel(new BorderLayout(8, 0));
        tokenRow.setOpaque(false);
        tokenField.setEditable(false);
        tokenField.setFont(Theme.mono(Font.PLAIN, 12));
        tokenField.setPreferredSize(new Dimension(320, 30));
        JButton copy = new JButton("Copy link");
        copy.addActionListener(e -> copyCalendarLink());
        JButton rotate = new JButton("Rotate…");
        rotate.addActionListener(e -> rotateToken());
        JPanel tokenButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        tokenButtons.setOpaque(false);
        tokenButtons.add(copy);
        tokenButtons.add(rotate);
        tokenRow.add(tokenField, BorderLayout.CENTER);
        tokenRow.add(tokenButtons, BorderLayout.EAST);
        row = addRow(form, row, "Calendar feed token", tokenRow,
                "Read-only feed for Booking.com, Agoda or a phone calendar. Rotating revokes every old link.");

        JPanel backupRow = new JPanel(new BorderLayout());
        backupRow.setOpaque(false);
        backupLabel.setFont(Theme.font(Font.PLAIN, 12));
        backupLabel.setForeground(Theme.MUTED);
        backupRow.add(backupLabel, BorderLayout.WEST);
        addRow(form, row, "Last database backup", backupRow,
                "Scheduled by scripts\\install-backup-task.bat. Keep a copy off this machine too.");

        JPanel card = new JPanel(new BorderLayout(0, 12));
        card.setOpaque(false);
        card.add(Ui.sectionLabel("WEBSITE & THIS SCREEN"), BorderLayout.NORTH);
        card.add(form, BorderLayout.CENTER);
        return card;
    }

    /** Version, this admin's terms acceptance and the log folder: the "what is installed" card. */
    private JPanel applicationCard() {
        termsLabel.setFont(Theme.font(Font.PLAIN, 12));
        termsLabel.setForeground(Theme.MUTED);
        logsFolderLabel.setFont(Theme.mono(Font.PLAIN, 11));
        logsFolderLabel.setForeground(Theme.MUTED);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        int row = 0;
        row = addRow(form, row, "Version",
                valueLabel(AppInfo.VERSION + "  ·  " + AppInfo.RELEASE),
                "The console build installed on this workstation.");
        row = addRow(form, row, "Your terms acceptance", termsLabel,
                "Each account accepts the current terms once; the version and time are recorded.");
        addRow(form, row, "Application logs", logsFolderLabel,
                "Rotating logs and startup errors, used for support calls.");

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        JButton openLogs = new JButton("Open logs folder");
        openLogs.addActionListener(e -> openLogsFolder());
        JButton about = new JButton("About this application");
        about.addActionListener(e -> AboutDialog.open(this, services, actor));
        actions.add(openLogs);
        actions.add(about);

        JPanel card = new JPanel(new BorderLayout(0, 12));
        card.setOpaque(false);
        card.add(Ui.sectionLabel("APPLICATION"), BorderLayout.NORTH);
        card.add(form, BorderLayout.CENTER);
        card.add(actions, BorderLayout.SOUTH);
        return card;
    }

    private void refreshApplicationInfo() {
        logsFolderLabel.setText(AppInfo.logFolder().toString());
        Async.runQuietly(() -> services.terms().acceptedAt(actor, AppInfo.TERMS_VERSION),
                accepted -> termsLabel.setText(accepted
                        .map(at -> "Version " + AppInfo.TERMS_VERSION + " accepted "
                                + Ui.dateTime(at))
                        .orElse("Not accepted yet — requested at the next sign-in.")),
                error -> termsLabel.setText("The acceptance record could not be read."));
    }

    private void openLogsFolder() {
        Path logs = AppInfo.logFolder();
        try {
            Files.createDirectories(logs);
            if (!Desktop.isDesktopSupported()) {
                Ui.info(this, "Application logs are in " + logs);
                return;
            }
            Desktop.getDesktop().open(logs.toFile());
        } catch (IOException | UnsupportedOperationException e) {
            Ui.warn(this, "Could not open the logs folder",
                    "Application logs are in " + logs + ".");
        }
    }

    private static JLabel valueLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(Theme.font(Font.PLAIN, 12));
        label.setForeground(Theme.TEXT);
        return label;
    }

    private int addRow(JPanel form, int row, String label, JComponent field, String hint) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = row;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 14, 24);
        JLabel name = new JLabel(label);
        name.setFont(Theme.font(Font.PLAIN, 13));
        name.setForeground(Theme.TEXT);
        form.add(name, c);

        JPanel stack = new JPanel();
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
        stack.setOpaque(false);
        field.setAlignmentX(Component.LEFT_ALIGNMENT);
        stack.add(field);
        stack.add(Box.createVerticalStrut(4));
        JLabel note = new JLabel(hint);
        note.setFont(Theme.font(Font.PLAIN, 11));
        note.setForeground(Theme.FAINT);
        note.setAlignmentX(Component.LEFT_ALIGNMENT);
        stack.add(note);

        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(0, 0, 14, 0);
        form.add(stack, c);
        return row + 1;
    }

    private static TimePicker timePicker() {
        TimePickerSettings settings = new TimePickerSettings();
        settings.setAllowKeyboardEditing(true);
        settings.setDisplaySpinnerButtons(true);
        settings.setDisplayToggleTimeMenuButton(false);
        settings.setFormatForDisplayTime("h:mm a");
        settings.formatsForParsing.add(java.time.format.DateTimeFormatter.ofPattern("h:mm a"));
        settings.formatsForParsing.add(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
        TimePicker picker = new TimePicker(settings);
        picker.setPreferredSize(new Dimension(110, 30));
        picker.setMaximumSize(new Dimension(110, 30));
        return picker;
    }

    private static JSpinner percentSpinner() {
        JSpinner spinner = new JSpinner(new SpinnerNumberModel(0.0, 0.0, 100.0, 0.5));
        spinner.setEditor(new JSpinner.NumberEditor(spinner, "0.00"));
        spinner.setPreferredSize(new Dimension(90, 30));
        spinner.setMaximumSize(new Dimension(90, 30));
        return spinner;
    }

    @Override
    public void onShown() {
        load();
    }

    private void load() {
        Async.runQuietly(() -> services.systemSettings().load(actor), this::apply, error -> {
        });
        refreshBackupStatus();
        refreshApplicationInfo();
    }

    private void apply(SystemSettings settings) {
        taxSpin.setValue(settings.taxPercent().doubleValue());
        serviceChargeSpin.setValue(settings.serviceChargePercent().doubleValue());
        discountSpin.setValue(settings.frontDeskMaxDiscountPercent());
        cancelSpin.setValue(settings.onlineCancelHours());
        idleSpin.setValue(settings.desktopIdleMinutes());
        checkInTimePicker.setTime(settings.checkInTime());
        checkOutTimePicker.setTime(settings.checkOutTime());
        currentToken = settings.icalToken();
        tokenField.setText(currentToken.isBlank() ? "(not set)" : currentToken);
    }

    private void save() {
        SystemSettings next = new SystemSettings(
                BigDecimal.valueOf(((Number) taxSpin.getValue()).doubleValue()),
                BigDecimal.valueOf(((Number) serviceChargeSpin.getValue()).doubleValue()),
                (Integer) cancelSpin.getValue(),
                (Integer) idleSpin.getValue(),
                (Integer) discountSpin.getValue(),
                currentToken,
                checkInTimePicker.getTime(),
                checkOutTimePicker.getTime());
        Async.run(saveButton, () -> services.systemSettings().save(actor, next), saved -> {
            apply(saved);
            Ui.info(this, "Settings saved. New quotes and bookings use them immediately.");
        });
    }

    private void copyCalendarLink() {
        if (currentToken.isBlank()) {
            Ui.warn(this, "No token yet", "Rotate a token in first.");
            return;
        }
        String link = "http://localhost:3000/api/calendar.ics?token=" + currentToken;
        Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(link), null);
        Ui.info(this, "Calendar link copied. Replace localhost with the address guests and "
                + "channel managers can reach.");
    }

    private void rotateToken() {
        if (!Ui.confirm(this, "Rotate the calendar token?\n\nEvery existing calendar "
                + "subscription link stops working immediately and must be re-added.",
                "Rotate token")) {
            return;
        }
        Async.run(tokenField, () -> services.systemSettings().rotateCalendarToken(actor),
                token -> {
                    currentToken = token;
                    tokenField.setText(token);
                    Ui.info(this, "New token generated. Re-subscribe any calendar that used the old link.");
                });
    }

    /** Shows the newest dump without asking the database anything. */
    private void refreshBackupStatus() {
        Path dir = Path.of("backups");
        if (!Files.isDirectory(dir)) {
            backupLabel.setText("No backups folder yet — see scripts\\backup.env.example");
            return;
        }
        try (Stream<Path> files = Files.list(dir)) {
            Optional<Path> newest = files
                    .filter(path -> path.getFileName().toString().endsWith(".sql"))
                    .max(Comparator.comparingLong(path -> path.toFile().lastModified()));
            if (newest.isEmpty()) {
                backupLabel.setText("No dump found — run scripts\\backup-daily.bat");
                return;
            }
            Path file = newest.get();
            long bytes = Files.size(file);
            LocalDateTime when = LocalDateTime.ofInstant(
                    java.time.Instant.ofEpochMilli(file.toFile().lastModified()),
                    ZoneId.systemDefault());
            backupLabel.setText(file.getFileName() + "  ·  " + Ui.dateTime(when)
                    + "  ·  " + Math.max(1, bytes / 1024) + " KB");
        } catch (IOException e) {
            backupLabel.setText("Backups folder could not be read");
        }
    }
}
