package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import com.sergis.resort.service.ReservationListItem;
import com.sergis.resort.service.TodaySnapshot;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * The default screen for the front desk: today's arrivals and departures, who is in house,
 * and how many rooms are still free tonight.
 */
public final class TodayPanel extends JPanel implements Refreshable {

    private final Services services;
    private final User actor;

    private final JLabel dateLabel = Ui.pageSubtitle("Today");
    private final JLabel availabilityLabel = new JLabel("Rooms available tonight: -");
    private final JLabel arrivalsTitle = Ui.sectionLabel("Arrivals today");
    private final JLabel departuresTitle = Ui.sectionLabel("Departures today");
    private final JLabel inHouseTitle = Ui.sectionLabel("In house");

    private final StayTableModel arrivalsModel = new StayTableModel();
    private final StayTableModel departuresModel = new StayTableModel();
    private final StayTableModel inHouseModel = new StayTableModel();
    private final JTable arrivalsTable = new JTable(arrivalsModel);
    private final JTable departuresTable = new JTable(departuresModel);
    private final JTable inHouseTable = new JTable(inHouseModel);

    private final JButton checkInButton = new JButton("Check in");
    private final JButton checkOutButton = new JButton("Check out");
    private final JButton paymentButton = Ui.primary("Add payment");
    private final JButton refreshButton = new JButton("Refresh");

    public TodayPanel(Services services, User actor) {
        this.services = services;
        this.actor = actor;
        setLayout(new BorderLayout(0, 16));
        setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));

        availabilityLabel.setFont(Theme.font(Font.BOLD, 12));
        availabilityLabel.setForeground(Theme.ACCENT);
        availabilityLabel.setOpaque(true);
        availabilityLabel.setBackground(Theme.ACCENT_SOFT);
        availabilityLabel.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        availabilityLabel.putClientProperty("JComponent.roundRect", true);

        JPanel text = new JPanel();
        text.setLayout(new javax.swing.BoxLayout(text, javax.swing.BoxLayout.Y_AXIS));
        text.setOpaque(false);
        text.add(Ui.pageTitle("Today"));
        text.add(javax.swing.Box.createVerticalStrut(3));
        text.add(dateLabel);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(availabilityLabel);
        actions.add(javax.swing.Box.createHorizontalStrut(6));
        actions.add(refreshButton);
        actions.add(checkInButton);
        actions.add(checkOutButton);
        actions.add(paymentButton);

        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setOpaque(false);
        header.add(text, BorderLayout.WEST);
        header.add(actions, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        JPanel sections = new JPanel(new GridLayout(3, 1, 0, 12));
        sections.setOpaque(false);
        sections.add(Ui.card(arrivalsTitle, Ui.tableScroll(arrivalsTable)));
        sections.add(Ui.card(departuresTitle, Ui.tableScroll(departuresTable)));
        sections.add(Ui.card(inHouseTitle, Ui.tableScroll(inHouseTable)));
        add(sections, BorderLayout.CENTER);

        refreshButton.addActionListener(e -> refresh());

        prepareTable(arrivalsTable);
        prepareTable(departuresTable);
        prepareTable(inHouseTable);

        checkInButton.addActionListener(e -> checkIn());
        checkOutButton.addActionListener(e -> checkOut());
        paymentButton.addActionListener(e -> addPayment());

        updateButtons();
        refresh();
    }

    private void prepareTable(JTable table) {
        Ui.styleTable(table);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        int[] widths = {180, 140, 110, 110, 70, 120, 120};
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }
        table.getColumnModel().getColumn(5).setCellRenderer(Ui.moneyRenderer());
        for (int column : new int[] {0, 1, 6}) {
            table.getColumnModel().getColumn(column).setCellRenderer(Ui.paddedTextRenderer());
        }
        table.getModel().addTableModelListener(e -> {
            if (table.getRowCount() == 0) {
                table.clearSelection();
            }
        });
        table.getSelectionModel().addListSelectionListener(e -> {
            if (table.getSelectedRow() >= 0) {
                for (JTable other : new JTable[] {arrivalsTable, departuresTable, inHouseTable}) {
                    if (other != table) {
                        other.clearSelection();
                    }
                }
            }
            updateButtons();
        });
    }

    @Override
    public void onShown() {
        refresh();
    }

    /** Reloads arrivals, departures, in-house guests and tonight's availability. */
    public void refresh() {
        Async.run(this, () -> services.reservations().today(actor), this::render);
    }

    private void render(TodaySnapshot snapshot) {
        dateLabel.setText(snapshot.date().format(
                DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy")));
        arrivalsModel.setRows(snapshot.arrivals());
        departuresModel.setRows(snapshot.departures());
        inHouseModel.setRows(snapshot.inHouse());
        setSectionTitle(arrivalsTitle, "Arrivals today", snapshot.arrivals().size());
        setSectionTitle(departuresTitle, "Departures today", snapshot.departures().size());
        setSectionTitle(inHouseTitle, "In house", snapshot.inHouse().size());
        availabilityLabel.setText(snapshot.roomsAvailableTonight()
                + (snapshot.roomsAvailableTonight() == 1 ? " room free tonight" : " rooms free tonight"));
        updateButtons();
    }

    /** "Arrivals today · none" reads better than an empty table with no explanation. */
    private static void setSectionTitle(JLabel label, String title, int count) {
        label.setText((title + (count == 0 ? "  ·  none" : "  ·  " + count))
                .toUpperCase(java.util.Locale.ROOT));
    }

    private ReservationListItem selected() {
        for (JTable table : new JTable[] {arrivalsTable, departuresTable, inHouseTable}) {
            int row = table.getSelectedRow();
            if (row >= 0) {
                StayTableModel model = (StayTableModel) table.getModel();
                return model.get(table.convertRowIndexToModel(row));
            }
        }
        return null;
    }

    private void checkIn() {
        ReservationListItem selected = selected();
        if (selected == null) {
            return;
        }
        final String reason;
        if (LocalDate.now().isBefore(selected.checkIn())) {
            if (actor.role() == Role.FRONT_DESK) {
                Ui.info(this, "This guest is not due until " + Ui.date(selected.checkIn()) + ".");
                return;
            }
            String entered = Ui.prompt(this,
                    "This guest is not due until " + Ui.date(selected.checkIn())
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
        ReservationListItem selected = selected();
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

    private void addPayment() {
        ReservationListItem selected = selected();
        if (selected == null) {
            return;
        }
        PaymentDialog.show(this, services, actor, selected, this::refresh);
    }

    private void updateButtons() {
        ReservationListItem selected = selected();
        checkInButton.setEnabled(selected != null && selected.status() == ReservationStatus.CONFIRMED);
        checkOutButton.setEnabled(selected != null && selected.status() == ReservationStatus.CHECKED_IN);
        paymentButton.setEnabled(selected != null);
    }
}
