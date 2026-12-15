package com.sergis.resort.ui;

import com.sergis.resort.service.ReservationListItem;

import javax.swing.table.AbstractTableModel;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Compact table for the Today screen: one stay per row. */
public final class StayTableModel extends AbstractTableModel {

    private static final String[] COLUMNS = {
            "Guest", "Room", "Check-in", "Check-out", "Guests",
            "Total", "Paid", "Balance", "Status", "Plan"
    };

    private List<ReservationListItem> rows = new ArrayList<>();

    public void setRows(List<ReservationListItem> rows) {
        this.rows = new ArrayList<>(rows);
        fireTableDataChanged();
    }

    public ReservationListItem get(int row) {
        return rows.get(row);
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
            case 4 -> Integer.class;
            case 5, 6, 7 -> BigDecimal.class;
            default -> String.class;
        };
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        ReservationListItem row = rows.get(rowIndex);
        return switch (columnIndex) {
            case 0 -> row.guestName();
            case 1 -> row.roomName();
            case 2 -> Ui.date(row.checkIn()) + "  " + Ui.time(row.checkInTime());
            case 3 -> Ui.date(row.checkOut()) + "  " + Ui.time(row.checkOutTime());
            case 4 -> row.numGuests();
            case 5 -> row.total();
            case 6 -> row.paid();
            case 7 -> row.balance();
            case 8 -> row.status().name();
            case 9 -> row.installment() ? "Installment" : "Standard";
            default -> "";
        };
    }
}
