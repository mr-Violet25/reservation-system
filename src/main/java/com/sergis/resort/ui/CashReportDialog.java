package com.sergis.resort.ui;

import com.github.lgooddatepicker.components.DatePicker;
import com.github.lgooddatepicker.components.DatePickerSettings;
import com.sergis.resort.Services;
import com.sergis.resort.model.PaymentMethod;
import com.sergis.resort.model.User;
import com.sergis.resort.service.CashReport;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Window;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * End-of-day cash reconciliation: what was taken and refunded through each method, so the
 * drawer can be counted against a number instead of memory.
 */
public final class CashReportDialog extends JDialog {

    private final Services services;
    private final User actor;
    private final DatePicker dayPicker;
    private final JLabel grossValue = new JLabel("-");
    private final JLabel refundsValue = new JLabel("-");
    private final JLabel netValue = new JLabel("-");
    private final MethodTableModel model = new MethodTableModel();
    private final JTable table = new JTable(model);
    private final JButton loadButton = Ui.primary("Show");

    private CashReportDialog(Window owner, Services services, User actor) {
        super(owner, "Cash report", ModalityType.APPLICATION_MODAL);
        this.services = services;
        this.actor = actor;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        DatePickerSettings settings = new DatePickerSettings();
        settings.setFormatForDatesCommonEra("MMM d, yyyy");
        settings.setFormatForDatesBeforeCommonEra("MMM d, yyyy");
        dayPicker = new DatePicker(settings);
        dayPicker.setDate(LocalDate.now());
        dayPicker.setPreferredSize(new Dimension(150, 28));

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        toolbar.setOpaque(false);
        toolbar.add(new JLabel("Business day"));
        toolbar.add(dayPicker);
        toolbar.add(loadButton);

        JPanel stats = new JPanel(new GridLayout(1, 3, 12, 0));
        stats.setOpaque(false);
        stats.add(Ui.statCard("Taken in", grossValue));
        stats.add(Ui.statCard("Refunded", refundsValue));
        stats.add(Ui.statCard("Net", netValue));

        Ui.styleTable(table);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        int[] widths = {170, 130, 130, 130, 90};
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }
        for (int column : new int[] {1, 2, 3}) {
            table.getColumnModel().getColumn(column).setCellRenderer(Ui.moneyRenderer());
        }
        table.getColumnModel().getColumn(0).setCellRenderer(Ui.paddedTextRenderer());
        table.getColumnModel().getColumn(4).setCellRenderer(Ui.paddedTextRenderer());

        JPanel north = new JPanel(new BorderLayout(0, 10));
        north.setOpaque(false);
        north.add(Ui.dialogHeader("Cash report",
                "Payments recorded on the chosen day, grouped by how they were paid."),
                BorderLayout.NORTH);
        JPanel controls = new JPanel(new BorderLayout(0, 10));
        controls.setOpaque(false);
        controls.add(Ui.card(toolbar), BorderLayout.NORTH);
        controls.add(stats, BorderLayout.CENTER);
        north.add(controls, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        footer.setOpaque(false);
        JButton close = new JButton("Close");
        close.addActionListener(e -> dispose());
        footer.add(close);
        JPanel south = new JPanel(new BorderLayout());
        south.setOpaque(false);
        south.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        south.add(footer, BorderLayout.EAST);

        getContentPane().setBackground(Theme.CANVAS);
        setLayout(new BorderLayout(0, 12));
        ((javax.swing.JComponent) getContentPane())
                .setBorder(BorderFactory.createEmptyBorder(0, 14, 14, 14));
        add(north, BorderLayout.NORTH);
        add(Ui.card(Ui.tableScroll(table)), BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);

        loadButton.addActionListener(e -> load());
        Ui.installEscape(this);
        load();
        pack();
        setMinimumSize(new Dimension(760, 520));
        setLocationRelativeTo(owner);
    }

    public static void show(java.awt.Component parent, Services services, User actor) {
        Window owner = parent == null ? null : javax.swing.SwingUtilities.getWindowAncestor(parent);
        new CashReportDialog(owner, services, actor).setVisible(true);
    }

    private void load() {
        LocalDate day = dayPicker.getDate();
        Async.run(loadButton, () -> services.reports().cashReport(actor, day), report -> {
            grossValue.setText(Ui.money(report.gross()));
            refundsValue.setText(Ui.money(report.refunds()));
            netValue.setText(Ui.money(report.net()));
            List<Row> rows = new ArrayList<>();
            for (Map.Entry<PaymentMethod, BigDecimal> entry : report.netByMethod().entrySet()) {
                rows.add(new Row(entry.getKey().name().replace('_', ' '),
                        report.grossByMethod().getOrDefault(entry.getKey(), BigDecimal.ZERO),
                        report.netByMethod().get(entry.getKey()).signum() < 0
                                ? report.netByMethod().get(entry.getKey()).negate()
                                : BigDecimal.ZERO,
                        entry.getValue(),
                        0));
            }
            model.setRows(rows);
        });
    }

    private record Row(String method, BigDecimal gross, BigDecimal refunds, BigDecimal net,
                       int count) {
    }

    private static final class MethodTableModel extends AbstractTableModel {

        private static final String[] COLUMNS = {"Method", "Taken in", "Refunded", "Net", "Entries"};
        private List<Row> rows = List.of();

        void setRows(List<Row> rows) {
            this.rows = List.copyOf(rows);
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
        public Class<?> getColumnClass(int columnIndex) {
            return switch (columnIndex) {
                case 1, 2, 3 -> BigDecimal.class;
                case 4 -> Integer.class;
                default -> String.class;
            };
        }

        @Override
        public Object getValueAt(int rowIndex, int columnIndex) {
            Row row = rows.get(rowIndex);
            return switch (columnIndex) {
                case 0 -> row.method();
                case 1 -> row.gross();
                case 2 -> row.refunds();
                case 3 -> row.net();
                default -> row.count();
            };
        }
    }
}
