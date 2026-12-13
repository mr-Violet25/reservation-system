package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import com.sergis.resort.service.ReservationListItem;
import com.sergis.resort.service.TodaySnapshot;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * The front-desk dashboard: today's four numbers, then arrivals, departures and in-house
 * lists. This is the screen staff live on, so the counts lead and the detail follows.
 */
public final class TodayPanel extends JPanel implements Refreshable {

    private final Services services;
    private final User actor;
    /** Reservation to keep selected across the five-second auto-refresh. */
    private Integer selectedStayId;

    private final JLabel arrivalsValue = new JLabel("—");
    private final JLabel departuresValue = new JLabel("—");
    private final JLabel inHouseValue = new JLabel("—");
    private final JLabel roomsValue = new JLabel("—");
    private final JLabel arrivalsTitle = Ui.sectionLabel("Arrivals today");
    private final JLabel departuresTitle = Ui.sectionLabel("Departures today");
    private final JLabel inHouseTitle = Ui.sectionLabel("In house");

    private final StayTableModel arrivalsModel = new StayTableModel();
    private final StayTableModel departuresModel = new StayTableModel();
    private final StayTableModel inHouseModel = new StayTableModel();
    private final JTable arrivalsTable = new EmptyTable(arrivalsModel, "No arrivals scheduled");
    private final JTable departuresTable = new EmptyTable(departuresModel, "No departures scheduled");
    private final JTable inHouseTable = new EmptyTable(inHouseModel, "No guests in house");

    private final JButton checkInButton = new JButton("Check in");
    private final JButton checkOutButton = new JButton("Check out");
    private final JButton paymentButton = Ui.primary("Add payment");
    private final JButton housekeepingButton = new JButton("Housekeeping");
    private final JButton refreshButton = new JButton("Refresh");

    public TodayPanel(Services services, User actor) {
        this.services = services;
        this.actor = actor;
        setLayout(new BorderLayout(0, 18));
        setBorder(BorderFactory.createEmptyBorder(22, 26, 22, 26));
        setOpaque(false);

        add(buildHeader(), BorderLayout.NORTH);
        add(buildBody(), BorderLayout.CENTER);

        refreshButton.addActionListener(e -> refresh());
        prepareTable(arrivalsTable);
        prepareTable(departuresTable);
        prepareTable(inHouseTable);
        checkInButton.addActionListener(e -> checkIn());
        checkOutButton.addActionListener(e -> checkOut());
        paymentButton.addActionListener(e -> addPayment());
        housekeepingButton.addActionListener(e ->
                HousekeepingDialog.show(this, services, actor));
        updateButtons();
        refresh();
    }

    private JPanel buildHeader() {
        JPanel heading = new JPanel();
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
        heading.setOpaque(false);
        JLabel overline = new JLabel("FRONT DESK");
        overline.setFont(Theme.font(Font.BOLD, 9));
        overline.setForeground(Theme.ACCENT);
        overline.setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 0));
        overline.setAlignmentX(Component.LEFT_ALIGNMENT);
        heading.add(overline);
        heading.add(Box.createVerticalStrut(7));
        JLabel title = Ui.pageTitle("Front Desk Overview");
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        heading.add(title);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(housekeepingButton);
        actions.add(refreshButton);
        actions.add(checkInButton);
        actions.add(checkOutButton);
        actions.add(paymentButton);

        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setOpaque(false);
        header.add(heading, BorderLayout.WEST);
        header.add(actions, BorderLayout.EAST);
        return header;
    }

    private JPanel buildBody() {
        JPanel metrics = new JPanel(new GridLayout(1, 4, 14, 0));
        metrics.setOpaque(false);
        metrics.add(Ui.metric("Arrivals", arrivalsValue, "Due to arrive", Theme.ACCENT));
        metrics.add(Ui.metric("Departures", departuresValue, "Due to leave", Theme.AMBER));
        metrics.add(Ui.metric("In house", inHouseValue, "Staying tonight", Theme.SEA));
        metrics.add(Ui.metric("Rooms free", roomsValue, "Bookable tonight", Theme.TEXT));

        JPanel body = new JPanel(new GridBagLayout());
        body.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(0, 0, 16, 0);
        c.gridy = 0;
        c.weighty = 0;
        body.add(metrics, c);

        c.fill = GridBagConstraints.BOTH;
        c.weighty = 1;
        c.insets = new Insets(0, 0, 12, 0);
        c.gridy = 1;
        body.add(Ui.card(arrivalsTitle, Ui.tableScroll(arrivalsTable)), c);
        c.gridy = 2;
        body.add(Ui.card(departuresTitle, Ui.tableScroll(departuresTable)), c);
        c.gridy = 3;
        c.insets = new Insets(0, 0, 0, 0);
        body.add(Ui.card(inHouseTitle, Ui.tableScroll(inHouseTable)), c);
        return body;
    }

    private void prepareTable(JTable table) {
        Ui.styleTable(table);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        int[] widths = {160, 120, 130, 130, 55, 100, 100, 100, 110};
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setCellRenderer(
                    column >= 5 && column <= 7 ? Ui.moneyRenderer() : Ui.paddedTextRenderer());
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
        ReservationListItem selected = selected();
        selectedStayId = selected == null ? null : selected.id();
        Async.runQuietly(() -> services.reservations().today(actor), this::render,
                error -> {
                });
    }

    private void render(TodaySnapshot snapshot) {
        arrivalsModel.setRows(snapshot.arrivals());
        departuresModel.setRows(snapshot.departures());
        inHouseModel.setRows(snapshot.inHouse());
        arrivalsValue.setText(String.valueOf(snapshot.arrivals().size()));
        departuresValue.setText(String.valueOf(snapshot.departures().size()));
        inHouseValue.setText(String.valueOf(snapshot.inHouse().size()));
        roomsValue.setText(String.valueOf(snapshot.roomsAvailableTonight()));
        setSectionTitle(arrivalsTitle, "Arrivals today", snapshot.arrivals().size());
        setSectionTitle(departuresTitle, "Departures today", snapshot.departures().size());
        setSectionTitle(inHouseTitle, "In house", snapshot.inHouse().size());

        // Keep the desk's current selection when the row is still present.
        boolean reselected = false;
        if (selectedStayId != null) {
            for (JTable table : new JTable[] { arrivalsTable, departuresTable, inHouseTable }) {
                StayTableModel model = (StayTableModel) table.getModel();
                for (int row = 0; row < model.getRowCount(); row++) {
                    if (model.get(row).id() == selectedStayId) {
                        table.setRowSelectionInterval(row, row);
                        reselected = true;
                        break;
                    }
                }
                if (reselected) {
                    break;
                }
            }
        }
        if (!reselected) {
            selectFirstRow();
        }
        updateButtons();
    }

    /** Gives the desk a starting selection so the relevant action is ready, not greyed out. */
    private void selectFirstRow() {
        for (JTable table : new JTable[] {arrivalsTable, inHouseTable, departuresTable}) {
            if (table.getRowCount() > 0) {
                table.setRowSelectionInterval(0, 0);
                return;
            }
        }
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
        checkInButton.setEnabled(selected != null && selected.status() == ReservationStatus.CONFIRMED
                && selected.balance().signum() <= 0);
        checkOutButton.setEnabled(selected != null && selected.status() == ReservationStatus.CHECKED_IN);
        paymentButton.setEnabled(selected != null);
    }

    /** A table that explains itself instead of showing a blank white field. */
    private static final class EmptyTable extends JTable {
        private final String emptyText;

        EmptyTable(javax.swing.table.TableModel model, String emptyText) {
            super(model);
            this.emptyText = emptyText;
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            if (getRowCount() > 0) {
                return;
            }
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.setFont(Theme.font(Font.PLAIN, 12));
                g.setColor(Theme.FAINT);
                FontMetrics metrics = g.getFontMetrics();
                int x = Math.max(16, (getWidth() - metrics.stringWidth(emptyText)) / 2);
                int y = Math.max(metrics.getAscent() + 8,
                        getHeight() / 2 + metrics.getAscent() / 2 - 3);
                g.drawString(emptyText, x, y);
            } finally {
                g.dispose();
            }
        }
    }
}
