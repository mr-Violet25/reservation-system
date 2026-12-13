package com.sergis.resort.ui;

import com.sergis.resort.service.ReservationListItem;

import javax.swing.table.AbstractTableModel;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** One guest's bookings, newest first, for the details area under the guest list. */
public final class GuestHistoryTableModel extends AbstractTableModel {

    private static final String[] COLUMNS = {"Room", "Check-in", "Check-out", "Guests", "Total", "Status"};

    private List<ReservationListItem> rows = new ArrayList<>();

    public void setRows(List<ReservationListItem> rows) {
        this.rows = new ArrayList<>(rows);
        fireTableDataChanged();
    }

    public void clear() {
        setRows(List.of());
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
            case 3 -> Integer.class;
            case 4 -> BigDecimal.class;
            default -> String.class;
        };
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        ReservationListItem row = rows.get(rowIndex);
        return switch (columnIndex) {
            case 0 -> row.roomName();
            case 1 -> Ui.date(row.checkIn()) + "  " + Ui.time(row.checkInTime());
            case 2 -> Ui.date(row.checkOut()) + "  " + Ui.time(row.checkOutTime());
            case 3 -> row.numGuests();
            case 4 -> row.total();
            case 5 -> row.status().name();
            default -> "";
        };
    }
}
