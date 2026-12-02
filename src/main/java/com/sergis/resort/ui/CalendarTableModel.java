package com.sergis.resort.ui;

import com.sergis.resort.model.Room;
import com.sergis.resort.service.ReservationListItem;

import javax.swing.table.AbstractTableModel;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Rooms down the side, days across the top. Each cell knows which stay occupies it and
 * whether that stay starts or ends there, so the view can draw one continuous bar instead
 * of repeating the guest name in every day.
 */
public final class CalendarTableModel extends AbstractTableModel {

    private static final DateTimeFormatter WEEKDAY = DateTimeFormatter.ofPattern("EEE");

    private List<Room> rooms = List.of();
    private LocalDate start = LocalDate.now();
    private int days = 14;
    private Map<String, ReservationListItem> cells = Map.of();

    public void setData(List<Room> rooms, LocalDate start, int days,
                        List<ReservationListItem> reservations) {
        this.rooms = List.copyOf(rooms);
        this.start = start;
        this.days = days;

        Map<String, ReservationListItem> built = new HashMap<>();
        LocalDate windowEnd = start.plusDays(days);
        for (ReservationListItem reservation : reservations) {
            LocalDate from = reservation.checkIn().isBefore(start) ? start : reservation.checkIn();
            LocalDate until = reservation.checkOut().isBefore(windowEnd)
                    ? reservation.checkOut() : windowEnd;
            for (LocalDate day = from; day.isBefore(until); day = day.plusDays(1)) {
                built.put(key(reservation.roomName(), day), reservation);
            }
        }
        this.cells = built;
        fireTableStructureChanged();
    }

    private static String key(String roomName, LocalDate day) {
        return roomName + "|" + day;
    }

    public LocalDate start() {
        return start;
    }

    public int days() {
        return days;
    }

    public Room getRoom(int row) {
        return rooms.get(row);
    }

    public LocalDate dateAt(int column) {
        return start.plusDays(column);
    }

    public ReservationListItem getReservation(int row, int column) {
        return cells.get(key(rooms.get(row).name(), dateAt(column)));
    }

    /** True when the stay's arrival falls on this cell, so the bar gets a rounded left cap. */
    public boolean isStart(int row, int column) {
        ReservationListItem reservation = getReservation(row, column);
        return reservation != null && reservation.checkIn().equals(dateAt(column));
    }

    /** True on the stay's last night. Checkout is half-open, so the bar ends the day before. */
    public boolean isEnd(int row, int column) {
        ReservationListItem reservation = getReservation(row, column);
        return reservation != null && reservation.checkOut().minusDays(1).equals(dateAt(column));
    }

    /** The guest name is drawn once, on the first night of the stay that is visible. */
    public boolean showsName(int row, int column) {
        ReservationListItem reservation = getReservation(row, column);
        if (reservation == null) {
            return false;
        }
        LocalDate firstVisible = reservation.checkIn().isBefore(start) ? start : reservation.checkIn();
        return dateAt(column).equals(firstVisible);
    }

    @Override
    public int getRowCount() {
        return rooms.size();
    }

    @Override
    public int getColumnCount() {
        return days;
    }

    @Override
    public String getColumnName(int column) {
        LocalDate date = dateAt(column);
        return WEEKDAY.format(date) + " " + date.getDayOfMonth();
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        if (!showsName(rowIndex, columnIndex)) {
            return "";
        }
        return getReservation(rowIndex, columnIndex).guestName();
    }
}
