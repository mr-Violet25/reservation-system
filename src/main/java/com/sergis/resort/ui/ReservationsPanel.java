package com.sergis.resort.ui;

import com.github.lgooddatepicker.components.DatePicker;
import com.github.lgooddatepicker.components.DatePickerSettings;
import com.sergis.resort.Services;
import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import com.sergis.resort.service.ReservationListItem;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JFileChooser;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.TableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Reservations tab: search and filters on top, the table below, and the actions the plan
 * allows for the selected row. Every action re-checks the rules in the service layer.
 */
public final class ReservationsPanel extends JPanel implements Refreshable {

    private static final Color NEW_TINT = new Color(0xFB, 0xEE, 0xE2);

    private final Services services;
    private final User actor;
    private final ReservationsTableModel model = new ReservationsTableModel();
    private final JTable table = new JTable(model);
    private final JTextField searchField = new JTextField(16);
    private final JComboBox<Object> statusCombo = new JComboBox<>();
    private final DatePicker fromPicker;
    private final DatePicker toPicker;

    private final JButton newButton = new JButton("New reservation");
    private final JButton editButton = new JButton("Edit");
    private final JButton checkInButton = new JButton("Check in");
    private final JButton checkOutButton = new JButton("Check out");
    private final JButton cancelButton = new JButton("Cancel booking");
    private final JButton confirmButton = new JButton("Confirm booking");
    private final JButton paymentButton = new JButton("Add payment");
    private final JButton printButton = new JButton("Print slip");
    private final JButton exportSheetButton = new JButton("Export event sheet");
    private final JButton installmentRemindersButton = new JButton("Installment reminders");
    private final JButton depositsButton = new JButton("Online deposits");
    private final JButton refreshButton = new JButton("Refresh");
    private final JButton newCountButton = new JButton();
    private final PaymentsTableModel historyModel = new PaymentsTableModel();
    private final JTable historyTable = new JTable(historyModel);
    private final JLabel historyTitle = Ui.sectionLabel("Payments  ·  select a reservation");
    private final JLabel resultLabel = Ui.pageSubtitle("Loading reservations…");

    public ReservationsPanel(Services services, User actor) {
        this.services = services;
        this.actor = actor;

        fromPicker = filterDatePicker();
        toPicker = filterDatePicker();
        styleNewBadge();

        setLayout(new BorderLayout(0, 12));
        setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));

        JPanel top = new JPanel();
        top.setLayout(new javax.swing.BoxLayout(top, javax.swing.BoxLayout.Y_AXIS));
        top.setOpaque(false);
        top.add(buildHeader());
        top.add(javax.swing.Box.createVerticalStrut(14));
        top.add(buildToolbar());
        add(top, BorderLayout.NORTH);
        add(buildContent(), BorderLayout.CENTER);

        Ui.styleTable(table);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        int[] widths = {44, 150, 125, 150, 150, 70, 70, 110, 110, 110, 100, 120, 90, 110};
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }
        // Keep the short headers from being elided on a narrow window.
        for (int column : new int[] {5, 6}) {
            table.getColumnModel().getColumn(column).setMinWidth(74);
        }
        for (int column : new int[] {7, 8, 9}) {
            table.getColumnModel().getColumn(column).setCellRenderer(Ui.moneyRenderer());
        }
        for (int column : new int[] {0, 1, 2, 10, 11, 12, 13}) {
            table.getColumnModel().getColumn(column).setCellRenderer(Ui.paddedTextRenderer());
        }
        // The detail pane below carries the reservation number, payment history and booking
        // source; hiding those columns keeps guest, stay dates and balance readable.
        for (int column : new int[] {13, 12, 10, 8, 0}) {
            table.removeColumn(table.getColumnModel().getColumn(column));
        }
        installNewRowRenderer();

        table.getSelectionModel().addListSelectionListener(e -> {
            updateButtons();
            loadHistory(selectedRow());
        });
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int row = table.rowAtPoint(e.getPoint());
                if (row >= 0) {
                    model.acknowledge(table.convertRowIndexToModel(row));
                    updateNewBadge();
                }
                if (e.getClickCount() == 2) {
                    editReservation();
                }
            }
        });

        newButton.addActionListener(e -> newReservation());
        editButton.addActionListener(e -> editReservation());
        checkInButton.addActionListener(e -> checkIn());
        checkOutButton.addActionListener(e -> checkOut());
        cancelButton.addActionListener(e -> cancelReservation());
        confirmButton.addActionListener(e -> confirmReservation());
        paymentButton.addActionListener(e -> addPayment());
        printButton.addActionListener(e -> ReservationSlip.print(this, selectedRow()));
        exportSheetButton.addActionListener(e -> exportEventSheet());
        installmentRemindersButton.addActionListener(e -> showInstallmentReminders());
        depositsButton.addActionListener(e ->
                DepositClaimsDialog.show(this, services, actor, this::refresh));
        refreshButton.addActionListener(e -> refresh());

        setPreferredSize(new Dimension(1000, 600));
        updateButtons();
        refresh();
    }

    private JPanel buildHeader() {
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        newButton.setText("New reservation");
        Ui.primary(newButton);
        actions.add(newCountButton);
        actions.add(refreshButton);
        actions.add(newButton);

        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setOpaque(false);
        JPanel text = new JPanel();
        text.setLayout(new javax.swing.BoxLayout(text, javax.swing.BoxLayout.Y_AXIS));
        text.setOpaque(false);
        text.add(Ui.pageTitle("Reservations"));
        text.add(javax.swing.Box.createVerticalStrut(3));
        text.add(resultLabel);
        header.add(text, BorderLayout.WEST);
        header.add(actions, BorderLayout.EAST);
        return header;
    }

    private void styleNewBadge() {
        newCountButton.setFont(Theme.font(Font.BOLD, 11));
        newCountButton.setForeground(Theme.ACCENT_DARK);
        newCountButton.setBackground(Theme.ACCENT_SOFT);
        newCountButton.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
        newCountButton.setOpaque(true);
        newCountButton.putClientProperty("JComponent.roundRect", true);
        newCountButton.setToolTipText("Click to mark all new reservations as seen");
        newCountButton.addActionListener(e -> {
            model.acknowledgeAll();
            updateNewBadge();
        });
        newCountButton.setVisible(false);
    }

    /** Wraps every column renderer so unacknowledged new bookings get a warm row tint. */
    private void installNewRowRenderer() {
        for (int column = 0; column < table.getColumnCount(); column++) {
            TableCellRenderer base = table.getColumnModel().getColumn(column).getCellRenderer();
            if (base == null) {
                base = table.getDefaultRenderer(
                        model.getColumnClass(table.convertColumnIndexToModel(column)));
            }
            TableCellRenderer delegate = base;
            table.getColumnModel().getColumn(column).setCellRenderer(
                    (source, value, selected, focused, row, viewColumn) -> {
                        Component component = delegate.getTableCellRendererComponent(
                                source, value, selected, focused, row, viewColumn);
                        if (!selected && model.isNew(source.convertRowIndexToModel(row))) {
                            component.setBackground(NEW_TINT);
                            component.setForeground(Theme.TEXT);
                            if (component instanceof JLabel label) {
                                label.setFont(Theme.font(Font.BOLD, 12));
                            }
                        }
                        return component;
                    });
        }
    }

    private void updateNewBadge() {
        int count = model.newCount();
        newCountButton.setVisible(count > 0);
        newCountButton.setText(count + " new");
    }

    private javax.swing.JSplitPane buildContent() {
        Ui.styleTable(historyTable);
        historyTable.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        int[] widths = {140, 110, 110, 90, 70, 110, 160, 260};
        for (int column = 0; column < widths.length; column++) {
            historyTable.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }
        historyTable.getColumnModel().getColumn(1).setCellRenderer(Ui.moneyRenderer());

        JPanel tableCard = Ui.card(Ui.tableScroll(table));
        JPanel historyCard = Ui.card(historyTitle, Ui.tableScroll(historyTable));

        javax.swing.JSplitPane split = new javax.swing.JSplitPane(
                javax.swing.JSplitPane.VERTICAL_SPLIT, tableCard, historyCard);
        split.setResizeWeight(0.6);
        split.setDividerLocation(0.6);
        split.setBorder(BorderFactory.createEmptyBorder());
        split.setOpaque(false);
        return split;
    }

    private void loadHistory(ReservationListItem item) {
        if (item == null) {
            historyModel.clear();
            historyTitle.setText("PAYMENTS  ·  SELECT A RESERVATION");
            return;
        }
        historyTitle.setText(("Payments for reservation #" + item.id() + " · " + item.guestName())
                .toUpperCase(java.util.Locale.ROOT));
        Async.run(historyTable, () -> services.payments().history(actor, item.id()), rows -> {
            historyModel.setRows(rows);
            if (rows.isEmpty()) {
                historyTitle.setText(("Payments for reservation #" + item.id()
                        + "  ·  none recorded yet").toUpperCase(java.util.Locale.ROOT));
            }
        });
    }

    private void addPayment() {
        ReservationListItem selected = selectedRow();
        if (selected == null) {
            Ui.info(this, "Select a reservation in the table first.");
            return;
        }
        PaymentDialog.show(this, services, actor, selected, () -> {
            refresh();
            loadHistory(selected);
        });
    }

    private JPanel buildToolbar() {
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        buttons.add(editButton);
        buttons.add(checkInButton);
        buttons.add(checkOutButton);
        buttons.add(paymentButton);
        buttons.add(depositsButton);
        buttons.add(exportSheetButton);
        buttons.add(installmentRemindersButton);
        buttons.add(printButton);
        cancelButton.setForeground(Theme.DANGER);
        buttons.add(confirmButton);
        buttons.add(cancelButton);

        statusCombo.addItem("All statuses");
        for (ReservationStatus status : ReservationStatus.values()) {
            if (status != ReservationStatus.CANCELLED) {
                statusCombo.addItem(status);
            }
        }
        statusCombo.addActionListener(e -> refresh());

        JPanel filters = new JPanel(new GridBagLayout());
        filters.setOpaque(false);
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.insets = new Insets(0, 0, 0, 8);
        constraints.anchor = GridBagConstraints.WEST;

        constraints.gridx = 0;
        filters.add(new JLabel("Search"), constraints);
        constraints.gridx = 1;
        searchField.setPreferredSize(new Dimension(200, 30));
        Ui.placeholder(searchField, "Guest, room or #id");
        filters.add(searchField, constraints);
        constraints.gridx = 2;
        filters.add(statusCombo, constraints);
        constraints.gridx = 3;
        filters.add(new JLabel("From"), constraints);
        constraints.gridx = 4;
        filters.add(fromPicker, constraints);
        constraints.gridx = 5;
        filters.add(new JLabel("To"), constraints);
        constraints.gridx = 6;
        filters.add(toPicker, constraints);
        constraints.gridx = 7;
        JButton applyButton = new JButton("Apply");
        applyButton.addActionListener(e -> refresh());
        filters.add(applyButton, constraints);
        constraints.gridx = 8;
        JButton clearFilters = new JButton("Clear filters");
        clearFilters.addActionListener(e -> {
            searchField.setText("");
            statusCombo.setSelectedIndex(0);
            fromPicker.setDate(null);
            toPicker.setDate(null);
            refresh();
        });
        filters.add(clearFilters, constraints);
        constraints.gridx = 9;
        constraints.weightx = 1;
        filters.add(new JLabel(""), constraints);

        JPanel filterCard = Ui.card(filters);

        JPanel toolbar = new JPanel();
        toolbar.setLayout(new javax.swing.BoxLayout(toolbar, javax.swing.BoxLayout.Y_AXIS));
        toolbar.setOpaque(false);
        toolbar.add(filterCard);
        toolbar.add(javax.swing.Box.createVerticalStrut(10));
        toolbar.add(buttons);
        return toolbar;
    }

    @Override
    public void onShown() {
        refresh();
    }

    /** Reloads the table with the current filters. */
    public void refresh() {
        String text = searchField.getText();
        ReservationStatus status = statusCombo.getSelectedItem() instanceof ReservationStatus value
                ? value : null;
        LocalDate from = fromPicker.getDate();
        LocalDate to = toPicker.getDate();

        // Preserve the selected reservation across the quiet auto-refresh so the desk
        // does not lose its place every five seconds.
        ReservationListItem previouslySelected = selectedRow();
        Integer previousId = previouslySelected == null ? null : previouslySelected.id();
        Async.runQuietly(() -> services.reservations().search(actor, text, status, from, to),
                rows -> {
            List<ReservationListItem> active = rows.stream()
                    .filter(row -> row.status() != ReservationStatus.CANCELLED)
                    .toList();
            model.setRows(active);
            resultLabel.setText(active.isEmpty() ? "No reservations match these filters."
                    : active.size() + (active.size() == 1 ? " reservation" : " reservations"));
            updateNewBadge();
            int targetRow = -1;
            if (previousId != null) {
                for (int i = 0; i < active.size(); i++) {
                    if (active.get(i).id() == previousId) {
                        targetRow = i;
                        break;
                    }
                }
            }
            if (targetRow >= 0 && targetRow < table.getRowCount()) {
                table.setRowSelectionInterval(targetRow, targetRow);
            } else {
                table.clearSelection();
                if (!active.isEmpty()) {
                    table.setRowSelectionInterval(0, 0);
                }
            }
            updateButtons();
        },
                error -> {
                });
    }

    private void newReservation() {
        ReservationDialog.show(this, services, actor, null, this::refresh);
    }

    private void editReservation() {
        ReservationListItem selected = selectedRow();
        if (selected == null) {
            return;
        }
        if (selected.status() != ReservationStatus.CONFIRMED) {
            Ui.info(this, "Only confirmed reservations can be edited. "
                    + "An in-house stay's dates can be shortened from the check-in screen.");
            return;
        }
        ReservationDialog.show(this, services, actor, selected, this::refresh);
    }

    private void checkIn() {
        ReservationListItem selected = selectedRow();
        if (selected == null) {
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        final String reason;
        if (now.isBefore(selected.checkInAt())) {
            String due = Ui.date(selected.checkIn()) + " " + Ui.time(selected.checkInTime());
            if (actor.role() == Role.FRONT_DESK) {
                Ui.info(this, "This guest is not due until " + due + ".");
                return;
            }
            String entered = Ui.prompt(this,
                    "This guest is not due until " + due
                            + ". Enter the reason for checking in early:",
                    "Early check-in");
            if (entered == null) {
                return;
            }
            reason = entered;
        } else {
            reason = null;
        }

        Async.run(this, () -> {
            services.reservations().checkIn(actor, selected.id(), reason);
            return null;
        }, ignored -> refresh());
    }

    private void checkOut() {
        ReservationListItem selected = selectedRow();
        if (selected == null) {
            return;
        }
        if (!Ui.confirm(this, "Check out " + selected.guestName() + " from " + selected.roomName() + "?",
                "Check out")) {
            return;
        }
        Async.run(this, () -> {
            services.reservations().checkOut(actor, selected.id());
            return null;
        }, ignored -> refresh());
    }

    private void cancelReservation() {
        ReservationListItem selected = selectedRow();
        if (selected == null) {
            return;
        }
        String message = "Cancel reservation #" + selected.id() + " for " + selected.guestName() + "?";
        if (selected.paid().signum() > 0) {
            message += "\n\n" + Ui.money(selected.paid())
                    + " has been paid; a refund may be due if your policy allows one.";
        }
        if (!Ui.confirm(this, message, "Cancel reservation")) {
            return;
        }

        Async.run(this, () -> {
            services.reservations().cancel(actor, selected.id());
            return null;
        }, ignored -> refresh());
    }

    private void confirmReservation() {
        ReservationListItem selected = selectedRow();
        if (selected == null) {
            return;
        }
        if (!Ui.confirm(this, "Confirm booking #" + selected.id() + " for " + selected.guestName()
                + "?\n\nThis marks the downpayment as verified and confirms the stay.", "Confirm booking")) {
            return;
        }
        Async.run(this, () -> {
            services.reservations().confirm(actor, selected.id());
            return null;
        }, ignored -> refresh());
    }

    private static DatePicker filterDatePicker() {
        DatePickerSettings settings = new DatePickerSettings();
        settings.setAllowEmptyDates(true);
        settings.setFormatForDatesCommonEra("MMM d, yyyy");
        settings.setFormatForDatesBeforeCommonEra("MMM d, yyyy");
        DatePicker picker = new DatePicker(settings);
        picker.setPreferredSize(new Dimension(150, 26));
        return picker;
    }

    private ReservationListItem selectedRow() {
        int viewRow = table.getSelectedRow();
        return viewRow < 0 ? null : model.get(table.convertRowIndexToModel(viewRow));
    }

    private void exportEventSheet() {
        ReservationListItem selected = selectedRow();
        if (selected == null) {
            Ui.info(this, "Select a reservation in the table first.");
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("event-sheet-" + selected.id() + ".txt"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File target = chooser.getSelectedFile();
        try {
            String packages = "";
            String notes = "";
            try {
                java.util.Optional<com.sergis.resort.model.Reservation> maybe =
                        services.reservations().find(actor, selected.id());
                if (maybe.isPresent()) {
                    com.sergis.resort.model.Reservation r = maybe.get();
                    packages = r.packages() == null ? "" : r.packages();
                    notes = r.notes() == null ? "" : r.notes();
                }
            } catch (com.sergis.resort.service.AccessDeniedException ignored) {
                // keep empty packages/notes
            }
            StringBuilder sheet = new StringBuilder();
            sheet.append("EVENT FUNCTION SHEET\n");
            sheet.append("===================\n\n");
            sheet.append("Reservation #: ").append(selected.id()).append('\n');
            sheet.append("Booking reference: ").append(selected.bookingReference()).append('\n');
            sheet.append("Guest: ").append(selected.guestName()).append('\n');
            sheet.append("Venue (room): ").append(selected.roomName()).append('\n');
            sheet.append("Guest count: ").append(selected.numGuests()).append('\n');
            sheet.append("Check-in: ").append(selected.checkIn()).append(' ')
                    .append(selected.checkInTime()).append('\n');
            sheet.append("Check-out: ").append(selected.checkOut()).append(' ')
                    .append(selected.checkOutTime()).append('\n');
            sheet.append("Nights: ").append(selected.nights()).append('\n');
            sheet.append("Status: ").append(selected.status()).append('\n');
            sheet.append("Total: ").append(Ui.money(selected.total())).append('\n');
            sheet.append("Paid: ").append(Ui.money(selected.paid())).append('\n');
            sheet.append("Balance: ").append(Ui.money(selected.balance())).append("\n\n");
            sheet.append("Catering / audio packages:\n");
            sheet.append(packages.isBlank() ? "(none selected)" : packages).append("\n\n");
            if (!notes.isBlank()) {
                sheet.append("Notes: ").append(notes).append('\n');
            }
            try (FileWriter writer = new FileWriter(target)) {
                writer.write(sheet.toString());
            }
            Ui.info(this, "Event sheet saved to " + target.getAbsolutePath());
        } catch (IOException | RuntimeException error) {
            Ui.showError(this, error);
        }
    }

    private void showInstallmentReminders() {
        try {
            java.util.List<com.sergis.resort.model.Payment> due =
                    services.payments().dueInstallments(actor, java.time.LocalDate.now());
            java.util.List<ReservationListItem> all = services.reservations().search(actor, "", null, null, null);
            java.util.List<com.sergis.resort.model.Payment> pending = new java.util.ArrayList<>();
            for (com.sergis.resort.model.Payment p : due) {
                ReservationListItem match = null;
                for (ReservationListItem r : all) {
                    if (r.id() == p.reservationId()) {
                        match = r;
                        break;
                    }
                }
                // A fully paid installment plan no longer needs a reminder.
                if (match != null && match.balance().signum() <= 0) {
                    continue;
                }
                pending.add(p);
            }
            if (pending.isEmpty()) {
                Ui.info(this, "No installment payments are due today.");
                return;
            }
            StringBuilder text = new StringBuilder();
            text.append("Installments due (as of today):\n\n");
            for (com.sergis.resort.model.Payment p : pending) {
                ReservationListItem match = null;
                for (ReservationListItem r : all) {
                    if (r.id() == p.reservationId()) {
                        match = r;
                        break;
                    }
                }
                String guest = (match == null) ? ("Reservation #" + p.reservationId()) : match.guestName();
                text.append("#")
                        .append(p.reservationId()).append("  ").append(guest).append('\n');
                if (match != null) {
                    text.append("  Room: ").append(match.roomName()).append('\n')
                            .append("  Check-in: ").append(Ui.date(match.checkIn())).append("  ")
                            .append(Ui.time(match.checkInTime()))
                            .append("   Check-out: ").append(Ui.date(match.checkOut())).append("  ")
                            .append(Ui.time(match.checkOutTime())).append('\n')
                            .append("  Total: ").append(Ui.money(match.total()))
                            .append("   Paid: ").append(Ui.money(match.paid()))
                            .append("   Balance: ").append(Ui.money(match.balance())).append('\n');
                }
                text.append("  Monthly: ").append(Ui.money(p.amount()))
                        .append("   Due: ").append(p.nextDueDate());
                if (p.installmentMonths() != null) {
                    text.append("   Term: ").append(p.installmentMonths()).append(" months");
                }
                text.append('\n').append('\n');
            }
            javax.swing.JTextArea area = new javax.swing.JTextArea(text.toString());
            area.setEditable(false);
            area.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 12));
            javax.swing.JScrollPane scroll = new javax.swing.JScrollPane(area);
            scroll.setPreferredSize(new java.awt.Dimension(560, 260));
            javax.swing.JOptionPane.showMessageDialog(this, scroll,
                    "Installment reminders", javax.swing.JOptionPane.INFORMATION_MESSAGE);
        } catch (com.sergis.resort.service.AccessDeniedException e) {
            Ui.showError(this, e);
        }
    }

    private void updateButtons() {
        ReservationListItem selected = selectedRow();
        boolean hasSelection = selected != null;
        editButton.setEnabled(hasSelection && selected.status() == ReservationStatus.CONFIRMED);
        checkInButton.setEnabled(hasSelection && selected.status() == ReservationStatus.CONFIRMED
                && selected.balance().signum() <= 0);
        checkOutButton.setEnabled(hasSelection && selected.status() == ReservationStatus.CHECKED_IN);
        cancelButton.setEnabled(hasSelection
                && (selected.status() == ReservationStatus.CONFIRMED
                    || selected.status() == ReservationStatus.PENDING));
        confirmButton.setEnabled(hasSelection && selected.status() == ReservationStatus.PENDING);
        paymentButton.setEnabled(true);
        printButton.setEnabled(hasSelection);
        exportSheetButton.setEnabled(hasSelection);
    }
}
