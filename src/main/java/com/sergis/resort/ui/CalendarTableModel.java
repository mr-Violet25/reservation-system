package com.sergis.resort.ui;

import com.sergis.resort.model.Room;
import com.sergis.resort.service.ReservationListItem;

import javax.swing.table.AbstractTableModel;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Rooms down the side, days across the top, guest names in booked cells. */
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

    public Room getRoom(int row) {
        return rooms.get(row);
    }

    public LocalDate dateAt(int column) {
        return start.plusDays(column);
    }

    public ReservationListItem getReservation(int row, int column) {
        return cells.get(key(rooms.get(row).name(), dateAt(column)));
    }

    public List<String> roomNames() {
        return rooms.stream().map(Room::name).toList();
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
        return "<html><div style='text-align:center;'><span style='font-size:9px;'>"
                + WEEKDAY.format(date) + "</span><br><b>" + date.getDayOfMonth()
                + "</b></div></html>";
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        ReservationListItem reservation = getReservation(rowIndex, columnIndex);
        return reservation == null ? "" : reservation.guestName();
    }
}
