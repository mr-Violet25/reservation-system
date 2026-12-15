package com.sergis.resort.ui;

import com.sergis.resort.model.AuditEntry;

import javax.swing.table.AbstractTableModel;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Read-only audit rows, as delivered by the service (newest first). */
public final class AuditTableModel extends AbstractTableModel {

    private static final String[] COLUMNS = {"When", "User", "Action", "Entity", "Details"};
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("MMM d, yyyy h:mm:ss a");

    private List<AuditEntry> rows = new ArrayList<>();

    public void setRows(List<AuditEntry> rows) {
        this.rows = new ArrayList<>(rows);
        fireTableDataChanged();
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
        AuditEntry entry = rows.get(rowIndex);
        return switch (columnIndex) {
            case 0 -> WHEN.format(entry.at());
            case 1 -> entry.username() == null ? "" : entry.username();
            case 2 -> entry.action();
            case 3 -> entry.entity() == null ? "" : entry.entity()
                    + (entry.entityId() == null ? "" : " #" + entry.entityId());
            case 4 -> entry.details() == null ? "" : entry.details();
            default -> "";
        };
    }
}
