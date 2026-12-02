package com.sergis.resort.ui;

import com.sergis.resort.model.GalleryItem;

import javax.swing.table.AbstractTableModel;
import java.util.ArrayList;
import java.util.List;

/** Table model for the website gallery tab. */
public final class GalleryTableModel extends AbstractTableModel {

    private static final String[] COLUMNS = {"Title", "Category", "Order", "Photo", "Status"};
    private List<GalleryItem> rows = new ArrayList<>();

    public void setRows(List<GalleryItem> rows) {
        this.rows = new ArrayList<>(rows);
        fireTableDataChanged();
    }

    public GalleryItem get(int row) {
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
        return columnIndex == 2 ? Integer.class : String.class;
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        GalleryItem item = rows.get(rowIndex);
        return switch (columnIndex) {
            case 0 -> item.title();
            case 1 -> item.category();
            case 2 -> item.sortOrder();
            case 3 -> item.imagePath() == null ? "Placeholder" : "Photo";
            case 4 -> item.active() ? "Visible" : "Hidden";
            default -> "";
        };
    }
}
