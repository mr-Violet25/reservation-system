package com.sergis.resort.ui;

import com.github.lgooddatepicker.components.DatePicker;
import com.github.lgooddatepicker.components.DatePickerSettings;
import com.sergis.resort.Services;
import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.model.Room;
import com.sergis.resort.model.User;
import com.sergis.resort.service.ReservationListItem;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.TableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.util.List;

/**
 * Two weeks of rooms by day. Booked cells are coloured by status and open that reservation;
 * an empty cell offers a new booking for that room and date.
 */
public final class CalendarPanel extends JPanel implements Refreshable {

    private static final int DAYS = 14;
    private static final Color CONFIRMED = new Color(0xDCE8F6);
    private static final Color CHECKED_IN = new Color(0xD8F0DC);
    private static final Color GRID = new Color(0xD9D9D9);

    private final Services services;
    private final User actor;

    private final CalendarTableModel model = new CalendarTableModel();
    private final JTable table = new JTable(model);
    private final JLabel rangeLabel = new JLabel();
    private final DatePicker jumpPicker;
    private LocalDate start = LocalDate.now();

    public CalendarPanel(Services services, User actor) {
        this.services = services;
        this.actor = actor;
        setLayout(new BorderLayout(0, 14));
        setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));

        jumpPicker = datePicker();
        jumpPicker.setDate(LocalDate.now());

        rangeLabel.setFont(Theme.font(Font.PLAIN, 13));
        rangeLabel.setForeground(Theme.MUTED);

        add(buildHeader(), BorderLayout.NORTH);

        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.setRowHeight(34);
        table.getTableHeader().setPreferredSize(new Dimension(0, 48));
        table.setShowGrid(false);
        table.setCellSelectionEnabled(false);
        table.setRowSelectionAllowed(false);
        table.setColumnSelectionAllowed(false);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setDefaultRenderer(Object.class, new CalendarCellRenderer(model, table));
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getButton() != MouseEvent.BUTTON1) {
                    return;
                }
                int row = table.rowAtPoint(event.getPoint());
                int column = table.columnAtPoint(event.getPoint());
                if (row >= 0 && column >= 0) {
                    openCell(row, column);
                }
            }
        });

        add(Ui.card(Ui.tableScroll(table)), BorderLayout.CENTER);

        load();
    }

    private JPanel buildHeader() {
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        controls.setOpaque(false);
        JButton previous = new JButton("‹ 14 days");
        previous.addActionListener(e -> {
            start = start.minusDays(DAYS);
            jumpPicker.setDate(start);
            load();
        });
        JButton next = new JButton("14 days ›");
        next.addActionListener(e -> {
            start = start.plusDays(DAYS);
            jumpPicker.setDate(start);
            load();
        });
        JButton today = new JButton("Today");
        today.addActionListener(e -> {
            start = LocalDate.now();
            jumpPicker.setDate(start);
            load();
        });
        controls.add(previous);
        controls.add(next);
        controls.add(today);
        JButton go = new JButton("Go");
        go.addActionListener(e -> {
            if (jumpPicker.getDate() != null) {
                start = jumpPicker.getDate();
                load();
            }
        });

        JPanel jump = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        jump.setOpaque(false);
        jump.add(new JLabel("Jump to"));
        jump.add(jumpPicker);
        jump.add(go);
        jump.add(javax.swing.Box.createHorizontalStrut(14));
        jump.add(legend("Confirmed", CONFIRMED));
        jump.add(legend("Checked in", CHECKED_IN));

        JPanel headerText = new JPanel();
        headerText.setLayout(new javax.swing.BoxLayout(headerText, javax.swing.BoxLayout.Y_AXIS));
        headerText.setOpaque(false);
        headerText.add(Ui.pageTitle("Calendar"));
        headerText.add(javax.swing.Box.createVerticalStrut(3));
        headerText.add(rangeLabel);

        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setOpaque(false);
        header.add(headerText, BorderLayout.WEST);
        header.add(controls, BorderLayout.EAST);

        JPanel top = new JPanel();
        top.setLayout(new javax.swing.BoxLayout(top, javax.swing.BoxLayout.Y_AXIS));
        top.setOpaque(false);
        top.add(header);
        top.add(javax.swing.Box.createVerticalStrut(14));
        top.add(Ui.card(jump));
        return top;
    }

    private static JLabel legend(String text, java.awt.Color colour) {
        JLabel label = new JLabel("  " + text + "  ");
        label.setOpaque(true);
        label.setBackground(colour);
        label.setFont(Theme.font(Font.PLAIN, 11));
        label.setForeground(Theme.TEXT);
        label.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        return label;
    }

    @Override
    public void onShown() {
        load();
    }

    private void load() {
        LocalDate from = start;
        LocalDate to = start.plusDays(DAYS);
        LocalDate requestedStart = start;
        Async.run(this, () -> {
            List<Room> rooms = services.rooms().list(actor).stream().filter(Room::active).toList();
            List<ReservationListItem> reservations = services.reservations().calendar(actor, from, to);
            return new Data(rooms, reservations);
        }, data -> render(requestedStart, data));
    }

    private void render(LocalDate requestedStart, Data data) {
        start = requestedStart;
        model.setData(data.rooms(), start, DAYS, data.reservations());
        rangeLabel.setText(Ui.date(start) + "  –  " + Ui.date(start.plusDays(DAYS - 1))
                + "  ·  " + (data.rooms().isEmpty() ? "no active rooms"
                : data.rooms().size() + " rooms"));

        for (int column = 0; column < model.getColumnCount(); column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(68);
        }
        JList<String> rowHeader = new JList<>(model.roomNames().toArray(new String[0]));
        rowHeader.setFixedCellWidth(130);
        rowHeader.setFixedCellHeight(table.getRowHeight());
        rowHeader.setBackground(table.getBackground());
        rowHeader.setFont(table.getFont());
        rowHeader.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, GRID));
        if (table.getParent() != null && table.getParent().getParent() instanceof JScrollPane scroll) {
            scroll.setRowHeaderView(rowHeader);
            scroll.setCorner(JScrollPane.UPPER_LEFT_CORNER, new JPanel());
        }
    }

    private void openCell(int row, int column) {
        ReservationListItem reservation = model.getReservation(row, column);
        Room room = model.getRoom(row);
        LocalDate date = model.dateAt(column);
        if (reservation != null) {
            ReservationDialog.show(this, services, actor, reservation, this::load);
            return;
        }
        if (!Ui.confirm(this, "Create a reservation for " + room.name() + " arriving " + Ui.date(date) + "?",
                "New reservation")) {
            return;
        }
        ReservationDialog.showNew(this, services, actor, room, date, this::load);
    }

    private static DatePicker datePicker() {
        DatePickerSettings settings = new DatePickerSettings();
        settings.setFormatForDatesCommonEra("MMM d, yyyy");
        settings.setFormatForDatesBeforeCommonEra("MMM d, yyyy");
        DatePicker picker = new DatePicker(settings);
        picker.setPreferredSize(new Dimension(150, 26));
        return picker;
    }

    private record Data(List<Room> rooms, List<ReservationListItem> reservations) {
    }

    private static final class CalendarCellRenderer implements TableCellRenderer {

        private final CalendarTableModel model;
        private final JTable table;
        private final JLabel label = new JLabel();

        private CalendarCellRenderer(CalendarTableModel model, JTable table) {
            this.model = model;
            this.table = table;
            label.setOpaque(true);
            label.setFont(Theme.font(Font.PLAIN, 11));
            label.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 1, GRID),
                    BorderFactory.createEmptyBorder(0, 7, 0, 6)));
        }

        @Override
        public Component getTableCellRendererComponent(JTable source, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            ReservationListItem reservation = model.getReservation(row, column);
            label.setText(value == null ? "" : value.toString());
            label.setToolTipText(null);
            LocalDate date = model.dateAt(column);
            boolean weekend = date.getDayOfWeek() == java.time.DayOfWeek.SATURDAY
                    || date.getDayOfWeek() == java.time.DayOfWeek.SUNDAY;
            if (reservation == null) {
                label.setBackground(date.equals(LocalDate.now()) ? new Color(0xEF, 0xF5, 0xF5)
                        : (weekend ? Theme.WEEKEND : Color.WHITE));
                label.setForeground(table.getForeground());
            } else {
                label.setBackground(reservation.status() == ReservationStatus.CHECKED_IN
                        ? CHECKED_IN : CONFIRMED);
                label.setForeground(table.getForeground());
                label.setToolTipText(reservation.guestName() + "  ·  " + reservation.status()
                        + "  ·  " + Ui.date(reservation.checkIn()) + " – "
                        + Ui.date(reservation.checkOut()) + "  ·  " + Ui.money(reservation.total()));
            }
            return label;
        }
    }
}
