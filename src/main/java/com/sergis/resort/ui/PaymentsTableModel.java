package com.sergis.resort.ui;

import com.sergis.resort.model.Payment;

import javax.swing.table.AbstractTableModel;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Payment history for one reservation, newest first. */
public final class PaymentsTableModel extends AbstractTableModel {

    private static final String[] COLUMNS = {"When", "Amount", "Method", "Type", "Months", "Next due", "Reference", "Note"};
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a");
    private static final DateTimeFormatter DUE = DateTimeFormatter.ofPattern("MMM d, yyyy");

    private List<Payment> rows = new ArrayList<>();

    public void setRows(List<Payment> rows) {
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
        return columnIndex == 1 ? BigDecimal.class : String.class;
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        Payment payment = rows.get(rowIndex);
        return switch (columnIndex) {
            case 0 -> payment.paidAt() == null ? "" : WHEN.format(payment.paidAt());
            case 1 -> payment.amount();
            case 2 -> payment.method().name();
            case 3 -> payment.installmentType() == null ? "—" : payment.installmentType().name();
            case 4 -> payment.installmentMonths() == null ? "—" : payment.installmentMonths();
            case 5 -> payment.nextDueDate() == null ? "—" : DUE.format(payment.nextDueDate());
            case 6 -> payment.reference();
            case 7 -> payment.note();
            default -> "";
        };
    }
}
