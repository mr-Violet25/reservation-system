package com.sergis.resort.ui;

import com.github.lgooddatepicker.components.DatePicker;
import com.github.lgooddatepicker.components.DatePickerSettings;
import com.sergis.resort.Services;
import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.model.User;
import com.sergis.resort.service.ReportSummary;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Occupancy, revenue and reservation counts for a date range, plus CSV export. */
public final class ReportsPanel extends JPanel {

    private final Services services;
    private final User actor;

    private final DatePicker fromPicker;
    private final DatePicker toPicker;
    private final JLabel occupancyValue = new JLabel("-");
    private final JLabel cancellationsValue = new JLabel("-");
    private final JLabel reservationsValue = new JLabel("-");
    private final RevenueTableModel revenueModel = new RevenueTableModel();
    private final StatusTableModel statusModel = new StatusTableModel();
    private final JButton generateButton = new JButton("Generate");
    private final JButton exportButton = new JButton("Export CSV");

    public ReportsPanel(Services services, User actor) {
        this.services = services;
        this.actor = actor;
        setLayout(new BorderLayout(0, 10));
        setBorder(BorderFactory.createEmptyBorder(10, 12, 12, 12));

        fromPicker = datePicker();
        toPicker = datePicker();
        LocalDate today = LocalDate.now();
        fromPicker.setDate(today.minusDays(29));
        toPicker.setDate(today.plusDays(1));

        add(buildToolbar(), BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 10));
        body.add(buildStats(), BorderLayout.NORTH);

        JTable revenueTable = new JTable(revenueModel);
        JTable statusTable = new JTable(statusModel);
        for (JTable table : new JTable[] {revenueTable, statusTable}) {
            Ui.styleTable(table);
            table.setRowHeight(26);
        }
        revenueTable.getColumnModel().getColumn(1).setCellRenderer(Ui.moneyRenderer());
        revenueTable.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        statusTable.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);

        JPanel tables = new JPanel(new GridLayout(1, 2, 12, 0));
        tables.add(titled("Revenue by room type", revenueTable));
        tables.add(titled("Reservations by status", statusTable));
        body.add(tables, BorderLayout.CENTER);
        add(body, BorderLayout.CENTER);

        generateButton.addActionListener(e -> generate());
        exportButton.addActionListener(e -> export());
        generate();
    }

    private JPanel buildToolbar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        bar.add(new JLabel("From"));
        bar.add(fromPicker);
        bar.add(new JLabel("To"));
        bar.add(toPicker);
        bar.add(generateButton);
        bar.add(exportButton);
        return bar;
    }

    private JPanel buildStats() {
        JPanel stats = new JPanel(new GridLayout(1, 3, 12, 0));
        stats.add(statCard("Occupancy", occupancyValue));
        stats.add(statCard("Cancellations", cancellationsValue));
        stats.add(statCard("Reservations", reservationsValue));
        return stats;
    }

    private JPanel statCard(String title, JLabel value) {
        JPanel card = new JPanel(new BorderLayout(0, 4));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(title),
                BorderFactory.createEmptyBorder(4, 10, 8, 10)));
        value.setFont(value.getFont().deriveFont(Font.BOLD, value.getFont().getSize2D() + 8f));
        card.add(value, BorderLayout.CENTER);
        card.setPreferredSize(new Dimension(200, 84));
        return card;
    }

    private JPanel titled(String title, JTable table) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder(title));
        panel.add(new JScrollPane(table), BorderLayout.CENTER);
        return panel;
    }

    /** The service treats the end as exclusive, so the picked end day is included in full. */
    private LocalDate rangeEnd() {
        LocalDate to = toPicker.getDate();
        return to == null ? null : to.plusDays(1);
    }

    private void generate() {
        LocalDate from = fromPicker.getDate();
        LocalDate to = rangeEnd();
        Async.run(generateButton, () -> services.reports().generate(actor, from, to), this::render);
    }

    private void render(ReportSummary summary) {
        occupancyValue.setText(summary.occupancyPercent().toPlainString() + "%");
        cancellationsValue.setText(Integer.toString(summary.cancellations()));
        reservationsValue.setText(Integer.toString(summary.reservationCount()));

        List<java.util.Map.Entry<String, BigDecimal>> revenue = new ArrayList<>(
                summary.revenueByRoomType().entrySet());
        revenue.sort(Comparator.comparing(java.util.Map.Entry<String, BigDecimal>::getKey));
        revenueModel.setRows(revenue);

        List<java.util.Map.Entry<ReservationStatus, Integer>> counts =
                new ArrayList<>(summary.countsByStatus().entrySet());
        counts.sort(Comparator.comparing(java.util.Map.Entry<ReservationStatus, Integer>::getKey));
        statusModel.setRows(counts);
    }

    private void export() {
        LocalDate from = fromPicker.getDate();
        LocalDate to = rangeEnd();
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Export reservations to CSV");
        chooser.setFileFilter(new FileNameExtensionFilter("CSV files", "csv"));
        chooser.setSelectedFile(new File("reservations-" + from + "-to-" + toPicker.getDate() + ".csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File file = chooser.getSelectedFile();
        if (!file.getName().toLowerCase().endsWith(".csv")) {
            file = new File(file.getParentFile(), file.getName() + ".csv");
        }
        Path target = file.toPath();

        Async.run(exportButton, () -> {
            services.reports().exportCsv(actor, from, to, target);
            return target;
        }, saved -> Ui.info(this, "Exported to " + saved));
    }

    private static DatePicker datePicker() {
        DatePickerSettings settings = new DatePickerSettings();
        settings.setFormatForDatesCommonEra("MMM d, yyyy");
        settings.setFormatForDatesBeforeCommonEra("MMM d, yyyy");
        DatePicker picker = new DatePicker(settings);
        picker.setPreferredSize(new Dimension(150, 26));
        return picker;
    }

    private static final class RevenueTableModel extends AbstractTableModel {

        private static final String[] COLUMNS = {"Room type", "Revenue"};
        private List<java.util.Map.Entry<String, BigDecimal>> rows = List.of();

        void setRows(List<java.util.Map.Entry<String, BigDecimal>> rows) {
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
            return columnIndex == 1 ? BigDecimal.class : String.class;
        }

        @Override
        public Object getValueAt(int rowIndex, int columnIndex) {
            java.util.Map.Entry<String, BigDecimal> row = rows.get(rowIndex);
            return columnIndex == 0 ? row.getKey() : row.getValue();
        }
    }

    private static final class StatusTableModel extends AbstractTableModel {

        private static final String[] COLUMNS = {"Status", "Reservations"};
        private List<java.util.Map.Entry<ReservationStatus, Integer>> rows = List.of();

        void setRows(List<java.util.Map.Entry<ReservationStatus, Integer>> rows) {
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
            return columnIndex == 1 ? Integer.class : String.class;
        }

        @Override
        public Object getValueAt(int rowIndex, int columnIndex) {
            java.util.Map.Entry<ReservationStatus, Integer> row = rows.get(rowIndex);
            return columnIndex == 0 ? row.getKey().name() : row.getValue();
        }
    }
}
