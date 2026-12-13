package com.sergis.resort.ui;

import com.sergis.resort.service.ReservationListItem;

import javax.swing.table.AbstractTableModel;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Table model for the reservations tab, including derived balance and payment status. */
public final class ReservationsTableModel extends AbstractTableModel {

    private static final String[] COLUMNS = {
            "#", "Guest", "Room", "Check-in", "Check-out", "Nights",
            "Guests", "Total", "Paid", "Balance", "Payment", "Status", "Source", "Booked at"
    };

    private static final int RECENT_MINUTES = 10;

    private List<ReservationListItem> rows = new ArrayList<>();
    private final Set<Integer> seenIds = new HashSet<>();
    private final Set<Integer> newIds = new HashSet<>();
    private final Set<Integer> acknowledgedIds = new HashSet<>();
    private boolean firstLoad = true;

    /**
     * Replaces the rows and flags bookings that are recent or appeared since the last load.
     * A booking the user has already acknowledged is never flagged again.
     */
    public void setRows(List<ReservationListItem> rows) {
        LocalDateTime recentCutoff = LocalDateTime.now().minusMinutes(RECENT_MINUTES);
        for (ReservationListItem row : rows) {
            if (acknowledgedIds.contains(row.id())) {
                continue;
            }
            boolean appearedNow = !firstLoad && !seenIds.contains(row.id());
            boolean recentlyBooked = row.createdAt() != null
                    && row.createdAt().isAfter(recentCutoff);
            if (appearedNow || recentlyBooked) {
                newIds.add(row.id());
            }
            seenIds.add(row.id());
        }
        firstLoad = false;
        this.rows = new ArrayList<>(rows);
        fireTableDataChanged();
    }

    /** True when this booking has appeared since the last load and has not been acknowledged. */
    public boolean isNew(int row) {
        return newIds.contains(rows.get(row).id());
    }

    /** How many of the current rows are still flagged as new. */
    public int newCount() {
        return (int) rows.stream().filter(row -> newIds.contains(row.id())).count();
    }

    public void acknowledge(int row) {
        int id = rows.get(row).id();
        acknowledgedIds.add(id);
        if (newIds.remove(id)) {
            fireTableRowsUpdated(row, row);
        }
    }

    public void acknowledgeAll() {
        if (!newIds.isEmpty()) {
            acknowledgedIds.addAll(newIds);
            newIds.clear();
            if (!rows.isEmpty()) {
                fireTableRowsUpdated(0, rows.size() - 1);
            }
        }
    }

    public ReservationListItem get(int row) {
        return rows.get(row);
    }

    public boolean isEmpty() {
        return rows.isEmpty();
    }

    @Override
    public int getRowCount() {
        return rows.size();
    }

    @Override
    public int getColumnCount() {
        return COLUMNS.length;
    }

    @Override
    public String getColumnName(int column) {
        return COLUMNS[column];
    }

    @Override
    public Class<?> getColumnClass(int columnIndex) {
        return switch (columnIndex) {
            case 5, 6 -> Long.class;
            case 7, 8, 9 -> java.math.BigDecimal.class;
            default -> String.class;
        };
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        ReservationListItem row = rows.get(rowIndex);
        return switch (columnIndex) {
            case 0 -> row.id();
            case 1 -> row.guestName();
            case 2 -> row.roomName();
            case 3 -> Ui.date(row.checkIn()) + "  " + Ui.time(row.checkInTime());
            case 4 -> Ui.date(row.checkOut()) + "  " + Ui.time(row.checkOutTime());
            case 5 -> row.nights();
            case 6 -> row.numGuests();
            case 7 -> row.total();
            case 8 -> row.paid();
            case 9 -> row.balance();
            case 10 -> row.paymentStatus().name();
            case 11 -> row.status().name();
            case 12 -> sourceLabel(row.bookingSource());
            case 13 -> Ui.dateTime(row.createdAt());
            default -> "";
        };
    }

    private static String sourceLabel(String bookingSource) {
        return "ONLINE".equalsIgnoreCase(bookingSource) ? "Online" : "";
    }
}
