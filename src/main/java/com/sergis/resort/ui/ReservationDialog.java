package com.sergis.resort.ui;

import com.github.lgooddatepicker.components.DatePicker;
import com.github.lgooddatepicker.components.DatePickerSettings;
import com.github.lgooddatepicker.components.TimePicker;
import com.github.lgooddatepicker.components.TimePickerSettings;
import com.sergis.resort.Services;
import com.sergis.resort.model.Guest;
import com.sergis.resort.model.InstallmentType;
import com.sergis.resort.model.PaymentMethod;
import com.sergis.resort.model.Reservation;
import com.sergis.resort.model.Room;
import com.sergis.resort.model.User;
import com.sergis.resort.service.InitialDeposit;
import com.sergis.resort.service.ReservationListItem;
import com.sergis.resort.service.ReservationQuote;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.SystemColor;
import java.awt.Window;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Creates or edits a reservation. Room choices come from the service (only free rooms), the
 * summary is priced by the service, and every save is re-validated by it.
 */
public final class ReservationDialog extends JDialog {

    private final Services services;
    private final User actor;
    private final ReservationListItem existing;
    private final Runnable onSaved;

    private final JTextField guestSearchField = new JTextField(12);
    private final JComboBox<Guest> guestCombo = new JComboBox<>();
    private final JButton newGuestButton = new JButton("New guest…");
    private final DatePicker checkInPicker;
    private final DatePicker checkOutPicker;
    private final TimePicker checkInTimePicker;
    private final TimePicker checkOutTimePicker;
    private final JSpinner guestCountSpinner = new JSpinner(new SpinnerNumberModel(1, 1, 20, 1));
    private final JComboBox<Room> roomCombo = new JComboBox<>();
    private final JTextField discountField = new JTextField("0", 6);
    private final JTextField depositField = new JTextField("0", 10);
    private final JComboBox<PaymentMethod> depositMethodCombo = new JComboBox<>(PaymentMethod.values());
    private final JComboBox<InstallmentType> depositInstallmentCombo = new JComboBox<>(InstallmentType.values());
    private final JComboBox<Integer> depositMonthsCombo = new JComboBox<>(new Integer[] { 3, 6, 12 });
    private final JPanel depositMonthsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
    private final JTextField depositReferenceField = new JTextField(12);
    private final JTextArea notesArea = new JTextArea(3, 28);
    private final JTextField packagesField = new JTextField(28);

    private final JLabel nightsValue = new JLabel("-");
    private final JLabel subtotalValue = new JLabel("-");
    private final JLabel seasonalValue = new JLabel("-");
    private final JLabel discountValue = new JLabel("-");
    private final JLabel serviceChargeValue = new JLabel("-");
    private final JLabel taxValue = new JLabel("-");
    private final JLabel totalValue = new JLabel("-");
    private final JLabel summaryMessage = new JLabel(" ");
    private final JButton saveButton = new JButton("Save");
    private final Timer quoteTimer;

    private BigDecimal currentTotal = BigDecimal.ZERO;
    private Integer pendingGuestId;
    private Integer pendingRoomId;
    private int availabilityGeneration;
    private int quoteGeneration;
    private boolean populating;

    private ReservationDialog(Window owner, Services services, User actor,
                              ReservationListItem existing, Runnable onSaved,
                              Integer initialRoomId, LocalDate initialCheckIn) {
        super(owner, existing == null ? "New reservation" : "Edit reservation #" + existing.id(),
                ModalityType.APPLICATION_MODAL);
        this.services = services;
        this.actor = actor;
        this.existing = existing;
        this.onSaved = onSaved;
        this.pendingRoomId = initialRoomId;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        checkInPicker = datePicker();
        checkOutPicker = datePicker();
        checkInTimePicker = timePicker();
        checkOutTimePicker = timePicker();

        quoteTimer = new Timer(250, e -> refreshQuote());
        quoteTimer.setRepeats(false);

        buildUi();
        installListeners();

        if (existing == null) {
            LocalDate start = initialCheckIn == null ? LocalDate.now() : initialCheckIn;
            checkInPicker.setDate(start);
            checkOutPicker.setDate(start.plusDays(1));
            checkInTimePicker.setTime(LocalTime.of(14, 0));
            checkOutTimePicker.setTime(LocalTime.of(12, 0));
            Async.runQuietly(() -> services.reservations().defaultCheckInTime(), time -> {
                if (existing == null && LocalTime.of(14, 0).equals(checkInTimePicker.getTime())) {
                    checkInTimePicker.setTime(time);
                }
            }, error -> { /* keep the standard fallback */ });
            Async.runQuietly(() -> services.reservations().defaultCheckOutTime(), time -> {
                if (existing == null && LocalTime.of(12, 0).equals(checkOutTimePicker.getTime())) {
                    checkOutTimePicker.setTime(time);
                }
            }, error -> { /* keep the standard fallback */ });
        }

        loadGuests("");
        loadRooms();
        if (existing != null) {
            loadExisting();
        }

        updateSaveEnabled();
        pack();
        setMinimumSize(new Dimension(600, 470));
        setLocationRelativeTo(owner);
        Ui.installEscape(this);
    }

    public static void show(Component parent, Services services, User actor,
                            ReservationListItem existing, Runnable onSaved) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        new ReservationDialog(owner, services, actor, existing, onSaved, null, null)
                .setVisible(true);
    }

    /** New reservation with the room and arrival date already chosen, as used by the calendar. */
    public static void showNew(Component parent, Services services, User actor, Room room,
                               LocalDate checkIn, Runnable onSaved) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        new ReservationDialog(owner, services, actor, null, onSaved, room.id(), checkIn)
                .setVisible(true);
    }

    private void buildUi() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(14, 18, 6, 18));
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.anchor = GridBagConstraints.WEST;
        constraints.insets = new Insets(0, 0, 10, 10);
        constraints.gridx = 0;
        constraints.gridy = 0;

        JPanel guestPicker = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        guestPicker.add(guestSearchField);
        JButton searchGuests = new JButton("Find");
        searchGuests.addActionListener(e -> findGuests());
        guestPicker.add(searchGuests);
        guestCombo.setPreferredSize(new Dimension(230, 26));
        roomCombo.setPreferredSize(new Dimension(340, 26));
        guestPicker.add(guestCombo);
        guestPicker.add(newGuestButton);
        addRow(form, constraints, 0, "Guest *", guestPicker);

        JPanel checkInPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        checkInPanel.add(checkInPicker);
        checkInPanel.add(checkInTimePicker);
        addRow(form, constraints, 1, "Check-in *", checkInPanel);

        JPanel checkOutPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        checkOutPanel.add(checkOutPicker);
        checkOutPanel.add(checkOutTimePicker);
        addRow(form, constraints, 2, "Check-out *", checkOutPanel);
        addRow(form, constraints, 3, "Guests *", guestCountSpinner);
        addRow(form, constraints, 4, "Room *", roomCombo);

        JPanel discountPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        discountPanel.add(discountField);
        JLabel discountHint = new JLabel(actor.role().has(com.sergis.resort.model.Permission.DISCOUNT_ANY)
                ? "percent (0–100)" : "percent (above the limit needs a Manager)");
        discountHint.setFont(discountHint.getFont().deriveFont(Font.PLAIN,
                discountHint.getFont().getSize2D() - 1f));
        discountHint.setForeground(SystemColor.textInactiveText);
        discountPanel.add(discountHint);
        addRow(form, constraints, 5, "Discount", discountPanel);

        if (existing == null) {
            JPanel depositWrapper = new JPanel();
            depositWrapper.setLayout(new BoxLayout(depositWrapper, BoxLayout.Y_AXIS));
            depositWrapper.setOpaque(false);
            JPanel depositPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
            depositPanel.setOpaque(false);
            depositPanel.add(new JLabel("₱"));
            depositPanel.add(depositField);
            depositPanel.add(depositMethodCombo);
            depositPanel.add(new JLabel("ref."));
            depositPanel.add(depositReferenceField);
            depositWrapper.add(depositPanel);
            JPanel typePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
            typePanel.setOpaque(false);
            typePanel.add(new JLabel("Type"));
            typePanel.add(depositInstallmentCombo);
            depositMonthsPanel.add(depositMonthsCombo);
            depositMonthsPanel.setOpaque(false);
            typePanel.add(depositMonthsPanel);
            depositWrapper.add(typePanel);
            addRow(form, constraints, 6, "Deposit", depositWrapper);
        }

        constraints.gridy = 7;
        constraints.gridx = 0;
        constraints.anchor = GridBagConstraints.NORTHWEST;
        form.add(new JLabel("Notes"), constraints);
        constraints.gridx = 1;
        constraints.gridwidth = 1;
        notesArea.setLineWrap(true);
        notesArea.setWrapStyleWord(true);
        form.add(new JScrollPane(notesArea), constraints);
        constraints.anchor = GridBagConstraints.WEST;

        constraints.gridy = 8;
        constraints.gridx = 0;
        constraints.anchor = GridBagConstraints.WEST;
        form.add(new JLabel("Packages"), constraints);
        constraints.gridx = 1;
        packagesField.setToolTipText("Catering / audio packages for the event sheet");
        form.add(packagesField, constraints);

        JPanel summary = new JPanel();
        summary.setLayout(new BoxLayout(summary, BoxLayout.Y_AXIS));
        summary.setBackground(Theme.SURFACE);
        summary.putClientProperty("JComponent.roundRect", true);
        summary.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.BORDER),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));
        JLabel summaryHeading = Ui.sectionLabel("Summary");
        summaryHeading.setAlignmentX(Component.LEFT_ALIGNMENT);
        summary.add(summaryHeading);
        summary.add(Box.createVerticalStrut(6));
        summary.add(summaryRow("Nights", nightsValue));
        summary.add(summaryRow("Subtotal", subtotalValue));
        summary.add(summaryRow("Seasonal adjustment", seasonalValue));
        summary.add(summaryRow("Discount", discountValue));
        summary.add(summaryRow("Service charge", serviceChargeValue));
        summary.add(summaryRow("Tax", taxValue));
        JLabel totalLabel = new JLabel("Total");
        totalLabel.setFont(totalLabel.getFont().deriveFont(Font.BOLD));
        totalValue.setFont(totalValue.getFont().deriveFont(Font.BOLD));
        summary.add(summaryRow("Total", totalValue, totalLabel));
        summaryMessage.setForeground(SystemColor.textInactiveText);
        summary.add(summaryMessage);
        summary.setPreferredSize(new Dimension(330, summary.getPreferredSize().height));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.setOpaque(false);
        JButton cancelButton = new JButton("Cancel");
        cancelButton.addActionListener(e -> dispose());
        saveButton.addActionListener(e -> save());
        buttons.add(Box.createHorizontalStrut(4));
        buttons.add(cancelButton);
        buttons.add(saveButton);

        JPanel south = new JPanel(new BorderLayout());
        south.setOpaque(false);
        south.setBorder(BorderFactory.createEmptyBorder(6, 18, 14, 18));
        south.add(summary, BorderLayout.EAST);
        south.add(buttons, BorderLayout.SOUTH);

        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.setOpaque(false);
        top.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel header = Ui.dialogHeader(existing == null ? "New reservation" : "Edit reservation",
                existing == null ? "Hold a room for a guest"
                        : "Reservation #" + existing.id() + "  ·  " + existing.guestName());
        header.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.setOpaque(false);
        form.setAlignmentX(Component.LEFT_ALIGNMENT);
        top.add(header);
        top.add(form);

        getContentPane().setBackground(Theme.SURFACE);
        setLayout(new BorderLayout());
        add(top, BorderLayout.NORTH);
        add(south, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(saveButton);

        guestCombo.setRenderer(namedRenderer(Guest::fullName));
        roomCombo.setRenderer(namedRenderer(room -> room.name() + "  ·  " + Ui.money(room.ratePerNight())
                + "  ·  sleeps " + room.capacity()));
        notesArea.setRows(3);
    }

    private void installListeners() {
        checkInPicker.addDateChangeListener(event -> {
            if (populating) {
                return;
            }
            LocalDate in = checkInPicker.getDate();
            LocalDate out = checkOutPicker.getDate();
            if (in != null && (out == null || !out.isAfter(in))) {
                checkOutPicker.setDate(in.plusDays(1));
            }
            loadRooms();
            scheduleQuote();
        });
        checkOutPicker.addDateChangeListener(event -> {
            if (!populating) {
                loadRooms();
                scheduleQuote();
            }
        });
        checkInTimePicker.addTimeChangeListener(event -> {
            if (!populating) {
                loadRooms();
                scheduleQuote();
                updateSaveEnabled();
            }
        });
        checkOutTimePicker.addTimeChangeListener(event -> {
            if (!populating) {
                loadRooms();
                scheduleQuote();
                updateSaveEnabled();
            }
        });
        roomCombo.addActionListener(e -> {
            if (!populating) {
                applyRoomCapacity();
                scheduleQuote();
                updateSaveEnabled();
            }
        });
        guestCombo.addActionListener(e -> {
            if (!populating) {
                updateSaveEnabled();
            }
        });
        discountField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                changed();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                changed();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                changed();
            }

            private void changed() {
                if (!populating) {
                    scheduleQuote();
                    updateSaveEnabled();
                }
            }
        });
        guestSearchField.addActionListener(e -> findGuests());
        if (existing == null) {
            depositInstallmentCombo.addActionListener(e -> {
                updateDepositInstallmentFields();
                splitDeposit();
            });
            depositMonthsCombo.addActionListener(e -> splitDeposit());
            updateDepositInstallmentFields();
        }
        newGuestButton.addActionListener(e -> {
            Guest created = GuestDialog.show(this, services, actor, null);
            if (created != null) {
                pendingGuestId = created.id();
                guestSearchField.setText("");
                loadGuests("");
            }
        });
    }

    private void loadExisting() {
        Async.run(this, () -> services.reservations().find(actor, existing.id()), maybe -> {
            maybe.ifPresent(reservation -> {
                populating = true;
                try {
                    checkInPicker.setDate(reservation.checkIn());
                    checkOutPicker.setDate(reservation.checkOut());
                    checkInTimePicker.setTime(reservation.checkInTime());
                    checkOutTimePicker.setTime(reservation.checkOutTime());
                    guestCountSpinner.setValue(reservation.numGuests());
                    discountField.setText(reservation.discountPercent().stripTrailingZeros().toPlainString());
                    notesArea.setText(reservation.notes() == null ? "" : reservation.notes());
                    packagesField.setText(reservation.packages() == null ? "" : reservation.packages());
                    pendingGuestId = reservation.guestId();
                    pendingRoomId = reservation.roomId();
                } finally {
                    populating = false;
                }
                loadGuests(guestSearchField.getText());
                loadRooms();
                updateSaveEnabled();
            });
        });
    }

    private void loadGuests(String query) {
        loadGuests(query, false);
    }

    /** What the Find button and Enter in the search field do. */
    private void findGuests() {
        loadGuests(guestSearchField.getText(), true);
    }

    private void loadGuests(String query, boolean reveal) {
        Async.run(guestCombo, () -> services.guests().search(actor, query), found -> {
            Guest wanted = pendingGuestId == null ? (Guest) guestCombo.getSelectedItem() : null;
            populating = true;
            try {
                guestCombo.removeAllItems();
                found.forEach(guestCombo::addItem);
                Integer targetId = pendingGuestId != null ? pendingGuestId
                        : (wanted == null ? null : wanted.id());
                if (targetId != null) {
                    selectGuest(targetId);
                }
                pendingGuestId = null;
                if (reveal && !found.isEmpty() && selectedGuest() == null) {
                    guestCombo.setSelectedIndex(0);
                }
            } finally {
                populating = false;
            }
            updateSaveEnabled();
            if (reveal) {
                revealGuests(found.size(), query);
            }
        });
    }

    /**
     * Shows the search result instead of leaving it behind a closed list: clicking Find used to
     * clear the selection with nothing on screen, so the matches were invisible until the arrow
     * was clicked again.
     */
    private void revealGuests(int matches, String query) {
        if (matches == 0) {
            String term = query == null ? "" : query.trim();
            Ui.warn(this, "No matching guests", term.isEmpty()
                    ? "There are no guests yet. Use \u201cNew guest\u2026\u201d to add the first one."
                    : "No guest matches \u201c" + term + "\u201d. Try part of the name, phone or email, "
                            + "or use \u201cNew guest\u2026\u201d.");
            return;
        }
        if (!guestCombo.isShowing()) {
            return;
        }
        guestCombo.requestFocusInWindow();
        guestCombo.showPopup();
    }

    private void loadRooms() {
        LocalDate in = checkInPicker.getDate();
        LocalDate out = checkOutPicker.getDate();
        LocalTime inTime = checkInTimePicker.getTime();
        LocalTime outTime = checkOutTimePicker.getTime();
        if (in == null || out == null || !out.isAfter(in)) {
            roomCombo.removeAllItems();
            return;
        }
        Integer excludeId = existing == null ? null : existing.id();
        Integer keep = pendingRoomId != null ? pendingRoomId : selectedRoomId();
        int generation = ++availabilityGeneration;

        Async.run(roomCombo, () -> inTime == null || outTime == null
                        ? services.reservations().availableRooms(actor, in, out, excludeId)
                        : services.reservations().availableRooms(actor, in, inTime, out, outTime,
                        excludeId), rooms -> {
            if (generation != availabilityGeneration) {
                return; // A newer date was chosen; this answer is stale.
            }
            populating = true;
            try {
                roomCombo.removeAllItems();
                rooms.forEach(roomCombo::addItem);
                if (keep != null) {
                    selectRoom(keep);
                }
                summaryMessage.setText(rooms.isEmpty() ? "No rooms are free for those dates." : " ");
            } finally {
                populating = false;
            }
            pendingRoomId = null;
            applyRoomCapacity();
            scheduleQuote();
            updateSaveEnabled();
        });
    }

    private void applyRoomCapacity() {
        Room room = selectedRoom();
        if (room == null) {
            return;
        }
        SpinnerNumberModel model = (SpinnerNumberModel) guestCountSpinner.getModel();
        model.setMaximum(room.capacity());
        if ((Integer) model.getValue() > room.capacity()) {
            model.setValue(room.capacity());
        }
    }

    private void scheduleQuote() {
        quoteTimer.restart();
    }

    private void refreshQuote() {
        Room room = selectedRoom();
        LocalDate in = checkInPicker.getDate();
        LocalDate out = checkOutPicker.getDate();
        if (room == null || in == null || out == null || !out.isAfter(in)) {
            showNoQuote();
            return;
        }

        BigDecimal discount;
        try {
            discount = Ui.parseMoney(discountField.getText());
        } catch (NumberFormatException e) {
            showNoQuote();
            summaryMessage.setText("Enter the discount as a number.");
            return;
        }

        int generation = ++quoteGeneration;
        Async.runQuietly(() -> services.reservations().quote(actor, room.id(), in, out, discount),
                quote -> {
                    if (generation != quoteGeneration) {
                        return;
                    }
                    renderQuote(quote);
                },
                error -> {
                    if (generation != quoteGeneration) {
                        return;
                    }
                    showNoQuote();
                    summaryMessage.setText(error.getMessage());
                });
    }

    private void renderQuote(ReservationQuote quote) {
        currentTotal = quote.total();
        nightsValue.setText(Long.toString(quote.nights()));
        subtotalValue.setText(Ui.money(quote.subtotal()));
        seasonalValue.setText(quote.seasonalAdjustment().signum() == 0
                ? "—" : Ui.money(quote.seasonalAdjustment()));
        discountValue.setText(quote.discountAmount().signum() == 0
                ? Ui.money(BigDecimal.ZERO)
                : "-" + Ui.money(quote.discountAmount()));
        serviceChargeValue.setText(Ui.money(quote.serviceCharge()));
        taxValue.setText(Ui.money(quote.taxAmount()));
        totalValue.setText(Ui.money(quote.total()));
        summaryMessage.setText(" ");
        splitDeposit();
    }

    private void showNoQuote() {
        currentTotal = BigDecimal.ZERO;
        nightsValue.setText("-");
        subtotalValue.setText("-");
        seasonalValue.setText("-");
        discountValue.setText("-");
        serviceChargeValue.setText("-");
        taxValue.setText("-");
        totalValue.setText("-");
    }

    private void save() {
        Guest guest = selectedGuest();
        Room room = selectedRoom();
        LocalDate in = checkInPicker.getDate();
        LocalDate out = checkOutPicker.getDate();
        LocalTime inTime = checkInTimePicker.getTime();
        LocalTime outTime = checkOutTimePicker.getTime();

        if (guest == null) {
            Ui.info(this, "Choose the guest, or add a new one.");
            return;
        }
        if (in == null || out == null || inTime == null || outTime == null) {
            Ui.info(this, "Choose the check-in and check-out dates and times.");
            return;
        }
        if (!out.isAfter(in)) {
            Ui.info(this, "Check-out must be after check-in.");
            return;
        }
        if (!out.atTime(outTime).isAfter(in.atTime(inTime))) {
            Ui.info(this, "Check-out must be after check-in.");
            return;
        }
        if (room == null) {
            Ui.info(this, "Choose a room that is free for those dates.");
            return;
        }

        BigDecimal discount;
        try {
            discount = Ui.parseMoney(discountField.getText());
        } catch (NumberFormatException e) {
            Ui.info(this, "Enter the discount as a number, for example 10.");
            return;
        }

        InitialDeposit deposit = null;
        if (existing == null) {
            BigDecimal amount;
            try {
                amount = Ui.parseMoney(depositField.getText());
            } catch (NumberFormatException e) {
                Ui.info(this, "Enter the deposit as a number, or 0 for none.");
                return;
            }
            if (amount.signum() > 0) {
                Integer months = (depositInstallmentCombo.getSelectedItem() == InstallmentType.INSTALLMENT)
                        ? (Integer) depositMonthsCombo.getSelectedItem() : null;
                deposit = new InitialDeposit(amount, (PaymentMethod) depositMethodCombo.getSelectedItem(),
                        depositReferenceField.getText(),
                        (InstallmentType) depositInstallmentCombo.getSelectedItem(), months);
            }
        }

        int guests = (Integer) guestCountSpinner.getValue();
        String notes = notesArea.getText();
        String packages = packagesField.getText();
        InitialDeposit finalDeposit = deposit;

        Async.run(saveButton, () -> existing == null
                        ? services.reservations().create(actor, guest.id(), room.id(), in, inTime,
                        out, outTime, guests, discount, notes, packages, finalDeposit)
                        : services.reservations().update(actor, existing.id(), room.id(), in, inTime,
                        out, outTime, guests, discount, notes, packages),
                saved -> {
                    onSaved.run();
                    dispose();
                },
                error -> {
                    Ui.showError(this, error);
                    loadRooms();
                });
    }

    private void updateDepositInstallmentFields() {
        InstallmentType type = (InstallmentType) depositInstallmentCombo.getSelectedItem();
        boolean isInstallment = type == InstallmentType.INSTALLMENT;
        depositMonthsPanel.setVisible(isInstallment);
        depositMonthsPanel.revalidate();
        depositMonthsPanel.repaint();
        revalidate();
        repaint();
    }

    private void splitDeposit() {
        if (existing != null || currentTotal == null || currentTotal.signum() <= 0) {
            return;
        }
        InstallmentType type = (InstallmentType) depositInstallmentCombo.getSelectedItem();
        if (type == InstallmentType.DOWN_PAYMENT) {
            BigDecimal half = currentTotal.multiply(new BigDecimal("0.5"))
                    .setScale(2, RoundingMode.HALF_UP);
            depositField.setText(half.toPlainString());
        } else if (type == InstallmentType.INSTALLMENT) {
            int months = (Integer) depositMonthsCombo.getSelectedItem();
            BigDecimal perMonth = currentTotal.divide(BigDecimal.valueOf(months), 2,
                    RoundingMode.HALF_UP);
            depositField.setText(perMonth.toPlainString());
        }
    }

    private void updateSaveEnabled() {
        boolean valid = selectedGuest() != null
                && selectedRoom() != null
                && stayValid()
                && discountParses();
        saveButton.setEnabled(valid);
    }

    private boolean stayValid() {
        LocalDate in = checkInPicker.getDate();
        LocalDate out = checkOutPicker.getDate();
        LocalTime inTime = checkInTimePicker.getTime();
        LocalTime outTime = checkOutTimePicker.getTime();
        return in != null && out != null && inTime != null && outTime != null
                && out.isAfter(in)
                && out.atTime(outTime).isAfter(in.atTime(inTime));
    }

    private boolean discountParses() {
        try {
            Ui.parseMoney(discountField.getText());
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private Guest selectedGuest() {
        Object value = guestCombo.getSelectedItem();
        return value instanceof Guest guest ? guest : null;
    }

    private Room selectedRoom() {
        Object value = roomCombo.getSelectedItem();
        return value instanceof Room room ? room : null;
    }

    private Integer selectedRoomId() {
        Room room = selectedRoom();
        return room == null ? null : room.id();
    }

    private void selectGuest(int guestId) {
        for (int i = 0; i < guestCombo.getItemCount(); i++) {
            Guest guest = guestCombo.getItemAt(i);
            if (guest.id() == guestId) {
                guestCombo.setSelectedIndex(i);
                return;
            }
        }
    }

    private void selectRoom(int roomId) {
        for (int i = 0; i < roomCombo.getItemCount(); i++) {
            Room room = roomCombo.getItemAt(i);
            if (room.id() == roomId) {
                roomCombo.setSelectedIndex(i);
                return;
            }
        }
    }

    private static <T> ListCellRenderer<? super T> namedRenderer(java.util.function.Function<T, String> text) {
        return new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean selected, boolean focused) {
                super.getListCellRendererComponent(list, value, index, selected, focused);
                if (value != null) {
                    @SuppressWarnings("unchecked")
                    T item = (T) value;
                    setText(text.apply(item));
                }
                return this;
            }
        };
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
        picker.setPreferredSize(new Dimension(110, 26));
        return picker;
    }

    private static DatePicker datePicker() {
        DatePickerSettings settings = new DatePickerSettings();
        // Same date style as the tables, so dates never look like two different systems.
        settings.setFormatForDatesCommonEra("MMM d, yyyy");
        settings.setFormatForDatesBeforeCommonEra("MMM d, yyyy");
        DatePicker picker = new DatePicker(settings);
        picker.setPreferredSize(new Dimension(170, 26));
        return picker;
    }

    private static JPanel summaryRow(String label, JLabel value) {
        return summaryRow(label, value, new JLabel(label));
    }

    private static JPanel summaryRow(String label, JLabel value, JLabel labelComponent) {
        JPanel row = new JPanel(new BorderLayout());
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.add(labelComponent, BorderLayout.WEST);
        value.setHorizontalAlignment(JLabel.RIGHT);
        value.setPreferredSize(new Dimension(110, value.getPreferredSize().height));
        row.add(value, BorderLayout.EAST);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
        return row;
    }

    private static void addRow(JPanel form, GridBagConstraints constraints, int row,
                               String label, Component field) {
        constraints.gridy = row;
        constraints.gridx = 0;
        constraints.anchor = GridBagConstraints.WEST;
        form.add(new JLabel(label), constraints);
        constraints.gridx = 1;
        constraints.insets = new Insets(0, 0, 10, 0);
        form.add(field, constraints);
        constraints.insets = new Insets(0, 0, 10, 10);
    }
}
