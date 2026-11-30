package com.sergis.resort.ui;

import com.sergis.resort.model.Room;

import javax.swing.table.AbstractTableModel;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Table model for the rooms tab. */
public final class RoomsTableModel extends AbstractTableModel {

    private static final String[] COLUMNS = {"Name", "Type", "Capacity", "Rate / night", "Status"};
    private List<Room> rows = new ArrayList<>();

    public void setRows(List<Room> rows) {
        this.rows = new ArrayList<>(rows);
        fireTableDataChanged();
    }

    public Room get(int row) {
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
            case 2 -> Integer.class;
            case 3 -> BigDecimal.class;
            default -> String.class;
        };
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        Room room = rows.get(rowIndex);
        return switch (columnIndex) {
            case 0 -> room.name();
            case 1 -> room.type();
            case 2 -> room.capacity();
            case 3 -> room.ratePerNight();
            case 4 -> room.active() ? "Active" : "Inactive";
            default -> "";
        };
    }
}
