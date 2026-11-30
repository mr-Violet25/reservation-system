package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import com.sergis.resort.service.ReservationListItem;
import com.sergis.resort.service.TodaySnapshot;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.time.LocalDate;

/**
 * The default screen for the front desk: today's arrivals and departures, who is in house,
 * and how many rooms are still free tonight.
 */
public final class TodayPanel extends JPanel {

    private final Services services;
    private final User actor;

    private final JLabel dateLabel = new JLabel("Today");
    private final JLabel availabilityLabel = new JLabel("Rooms available tonight: -");

    private final StayTableModel arrivalsModel = new StayTableModel();
    private final StayTableModel departuresModel = new StayTableModel();
    private final StayTableModel inHouseModel = new StayTableModel();
    private final JTable arrivalsTable = new JTable(arrivalsModel);
    private final JTable departuresTable = new JTable(departuresModel);
    private final JTable inHouseTable = new JTable(inHouseModel);

    private final JButton checkInButton = new JButton("Check in");
    private final JButton checkOutButton = new JButton("Check out");
    private final JButton paymentButton = new JButton("Add payment");

    private final JPanel arrivalsSection;
    private final JPanel departuresSection;
    private final JPanel inHouseSection;

    public TodayPanel(Services services, User actor) {
        this.services = services;
        this.actor = actor;
        setLayout(new BorderLayout(0, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 12, 12, 12));

        dateLabel.setFont(dateLabel.getFont().deriveFont(Font.BOLD,
                dateLabel.getFont().getSize2D() + 4f));
        availabilityLabel.setFont(availabilityLabel.getFont().deriveFont(Font.BOLD));

        JPanel heading = new JPanel(new BorderLayout());
        heading.add(dateLabel, BorderLayout.WEST);
        heading.add(availabilityLabel, BorderLayout.EAST);
        add(heading, BorderLayout.NORTH);

        JPanel sections = new JPanel();
        sections.setLayout(new BoxLayout(sections, BoxLayout.Y_AXIS));
        arrivalsSection = section("Arrivals today", arrivalsTable);
        departuresSection = section("Departures today", departuresTable);
        inHouseSection = section("In house", inHouseTable);
        sections.add(arrivalsSection);
        sections.add(departuresSection);
        sections.add(inHouseSection);
        add(sections, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        JButton refreshButton = new JButton("Refresh");
        refreshButton.addActionListener(e -> refresh());
        actions.add(refreshButton);
        actions.add(checkInButton);
        actions.add(checkOutButton);
        actions.add(paymentButton);
        add(actions, BorderLayout.SOUTH);

        prepareTable(arrivalsTable);
        prepareTable(departuresTable);
        prepareTable(inHouseTable);

        checkInButton.addActionListener(e -> checkIn());
        checkOutButton.addActionListener(e -> checkOut());
        paymentButton.addActionListener(e -> addPayment());

        updateButtons();
        refresh();
    }

    private JPanel section(String title, JTable table) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder(title));
        JScrollPane scroll = new JScrollPane(table);
        scroll.setPreferredSize(new Dimension(900, 150));
        panel.add(scroll, BorderLayout.CENTER);
        panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 190));
        return panel;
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

    /** Reloads arrivals, departures, in-house guests and tonight's availability. */
    public void refresh() {
        Async.run(this, () -> services.reservations().today(actor), this::render);
    }

    private void render(TodaySnapshot snapshot) {
        dateLabel.setText("Today · " + Ui.date(snapshot.date()));
        arrivalsModel.setRows(snapshot.arrivals());
        departuresModel.setRows(snapshot.departures());
        inHouseModel.setRows(snapshot.inHouse());
        setSectionTitle(arrivalsSection, "Arrivals today", snapshot.arrivals().size());
        setSectionTitle(departuresSection, "Departures today", snapshot.departures().size());
        setSectionTitle(inHouseSection, "In house", snapshot.inHouse().size());
        availabilityLabel.setText("Rooms available tonight: " + snapshot.roomsAvailableTonight());
        updateButtons();
    }

    /** "Arrivals today · none" reads better than an empty table with no explanation. */
    private static void setSectionTitle(JPanel section, String title, int count) {
        if (section.getBorder() instanceof javax.swing.border.TitledBorder border) {
            border.setTitle(title + (count == 0 ? "  ·  none" : "  ·  " + count));
            section.repaint();
        }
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
