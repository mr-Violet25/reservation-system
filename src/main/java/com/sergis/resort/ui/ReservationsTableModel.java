package com.sergis.resort.ui;

import com.sergis.resort.service.ReservationListItem;

import javax.swing.table.AbstractTableModel;
import java.util.ArrayList;
import java.util.List;

/** Table model for the reservations tab, including derived balance and payment status. */
public final class ReservationsTableModel extends AbstractTableModel {

    private static final String[] COLUMNS = {
            "#", "Guest", "Room", "Check-in", "Check-out", "Nights",
            "Guests", "Total", "Paid", "Balance", "Payment", "Status", "Source"
    };

    private List<ReservationListItem> rows = new ArrayList<>();

    public void setRows(List<ReservationListItem> rows) {
        this.rows = new ArrayList<>(rows);
        fireTableDataChanged();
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
            case 3 -> Ui.date(row.checkIn());
            case 4 -> row.checkOut();
            case 5 -> row.nights();
            case 6 -> row.numGuests();
            case 7 -> row.total();
            case 8 -> row.paid();
            case 9 -> row.balance();
            case 10 -> row.paymentStatus().name();
            case 11 -> row.status().name();
            case 12 -> sourceLabel(row.bookingSource());
            default -> "";
        };
    }

    private static String sourceLabel(String bookingSource) {
        return "ONLINE".equalsIgnoreCase(bookingSource) ? "Online" : "";
    }
}
