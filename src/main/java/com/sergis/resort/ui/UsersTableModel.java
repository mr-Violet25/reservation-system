package com.sergis.resort.ui;

import com.sergis.resort.model.User;

import javax.swing.table.AbstractTableModel;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Staff accounts: one user per row. */
public final class UsersTableModel extends AbstractTableModel {

    private static final String[] COLUMNS = {"Username", "Full name", "Role", "Active", "Last login"};
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a");

    private List<User> rows = new ArrayList<>();

    public void setRows(List<User> rows) {
        this.rows = new ArrayList<>(rows);
        fireTableDataChanged();
    }

    public User get(int row) {
        return rows.get(row);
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
        return columnIndex == 3 ? Boolean.class : String.class;
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        User user = rows.get(rowIndex);
        return switch (columnIndex) {
            case 0 -> user.username();
            case 1 -> user.fullName();
            case 2 -> UserDialog.roleLabel(user.role());
            case 3 -> user.active();
            case 4 -> user.lastLogin() == null ? "Never" : WHEN.format(user.lastLogin());
            default -> "";
        };
    }
}
