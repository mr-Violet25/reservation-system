package com.sergis.resort.ui;

import com.sergis.resort.model.Guest;

import javax.swing.table.AbstractTableModel;
import java.util.ArrayList;
import java.util.List;

/** Table model for the guests tab. */
public final class GuestsTableModel extends AbstractTableModel {

    private static final String[] COLUMNS = {"Name", "Phone", "Email", "Notes"};
    private List<Guest> rows = new ArrayList<>();

    public void setRows(List<Guest> rows) {
        this.rows = new ArrayList<>(rows);
        fireTableDataChanged();
    }

    public Guest get(int row) {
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
    public Object getValueAt(int rowIndex, int columnIndex) {
        Guest guest = rows.get(rowIndex);
        return switch (columnIndex) {
            case 0 -> guest.fullName();
            case 1 -> guest.phone();
            case 2 -> guest.email();
            case 3 -> guest.notes();
            default -> "";
        };
    }
}
