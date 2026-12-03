package com.sergis.resort.ui;

import com.github.lgooddatepicker.components.DatePicker;
import com.github.lgooddatepicker.components.DatePickerSettings;
import com.sergis.resort.Services;
import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.model.User;
import com.sergis.resort.service.ReportSummary;

import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Occupancy, ADR, RevPAR, revenue mix and reservation counts for a date range, plus CSV
 * export and the end-of-day cash reconciliation.
 */
public final class ReportsPanel extends JPanel implements Refreshable {

    private final Services services;
    private final User actor;

    private final DatePicker fromPicker;
    private final DatePicker toPicker;
    private final JLabel occupancyValue = new JLabel("-");
    private final JLabel adrValue = new JLabel("-");
    private final JLabel revparValue = new JLabel("-");
    private final JLabel nightsValue = new JLabel("-");
    private final JLabel cancellationsValue = new JLabel("-");
    private final JLabel reservationsValue = new JLabel("-");
    private final RevenueTableModel revenueModel = new RevenueTableModel();
    private final SourceTableModel sourceModel = new SourceTableModel();
    private final StatusTableModel statusModel = new StatusTableModel();
    private final ChargesTableModel chargesModel = new ChargesTableModel();
    private final JButton generateButton = new JButton("Generate");
    private final JButton exportButton = new JButton("Export CSV");
    private final JButton cashButton = new JButton("Cash report");

    public ReportsPanel(Services services, User actor) {
        this.services = services;
        this.actor = actor;
        setLayout(new BorderLayout(0, 14));
        setBorder(javax.swing.BorderFactory.createEmptyBorder(20, 22, 20, 22));

        fromPicker = datePicker();
        toPicker = datePicker();
        LocalDate today = LocalDate.now();
        fromPicker.setDate(today.minusDays(29));
        // rangeEnd() adds the inclusive day back, so the picker shows the real last day.
        toPicker.setDate(today);

        JPanel body = new JPanel(new BorderLayout(0, 14));
        body.setOpaque(false);
        body.add(buildStats(), BorderLayout.NORTH);

        JTable revenueTable = new JTable(revenueModel);
        JTable sourceTable = new JTable(sourceModel);
        JTable statusTable = new JTable(statusModel);
        JTable chargesTable = new JTable(chargesModel);
        for (JTable table : new JTable[] {revenueTable, sourceTable, statusTable, chargesTable}) {
            Ui.styleTable(table);
            table.setRowHeight(26);
        }
        revenueTable.getColumnModel().getColumn(1).setCellRenderer(Ui.moneyRenderer());
        sourceTable.getColumnModel().getColumn(1).setCellRenderer(Ui.moneyRenderer());
        chargesTable.getColumnModel().getColumn(1).setCellRenderer(Ui.moneyRenderer());

        JPanel tables = new JPanel(new GridLayout(2, 2, 14, 14));
        tables.setOpaque(false);
        tables.add(Ui.card(Ui.sectionLabel("Revenue by room type"), Ui.tableScroll(revenueTable)));
        tables.add(Ui.card(Ui.sectionLabel("Revenue by booking source"), Ui.tableScroll(sourceTable)));
        tables.add(Ui.card(Ui.sectionLabel("Reservations by status"), Ui.tableScroll(statusTable)));
        tables.add(Ui.card(Ui.sectionLabel("Charges collected"), Ui.tableScroll(chargesTable)));
        body.add(tables, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        Ui.primary(generateButton);
        actions.add(cashButton);
        actions.add(exportButton);
        actions.add(generateButton);

        JPanel headerText = new JPanel();
        headerText.setLayout(new javax.swing.BoxLayout(headerText, javax.swing.BoxLayout.Y_AXIS));
        headerText.setOpaque(false);
        headerText.add(Ui.pageTitle("Reports"));
        headerText.add(javax.swing.Box.createVerticalStrut(3));
        headerText.add(Ui.pageSubtitle("Occupancy, ADR, RevPAR and revenue for a chosen range"));

        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setOpaque(false);
        header.add(headerText, BorderLayout.WEST);
        header.add(actions, BorderLayout.EAST);

        JPanel top = new JPanel();
        top.setLayout(new javax.swing.BoxLayout(top, javax.swing.BoxLayout.Y_AXIS));
        top.setOpaque(false);
        top.add(header);
        top.add(javax.swing.Box.createVerticalStrut(14));
        top.add(Ui.card(buildToolbar()));
        add(top, BorderLayout.NORTH);
        add(body, BorderLayout.CENTER);

        generateButton.addActionListener(e -> generate());
        exportButton.addActionListener(e -> export());
        cashButton.addActionListener(e -> CashReportDialog.show(this, services, actor));
        generate();
    }

    private JPanel buildToolbar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        bar.setOpaque(false);
        bar.add(new JLabel("From"));
        bar.add(fromPicker);
        bar.add(new JLabel("To"));
        bar.add(toPicker);
        return bar;
    }

    private JPanel buildStats() {
        JPanel stats = new JPanel(new GridLayout(2, 3, 14, 10));
        stats.setOpaque(false);
        stats.add(Ui.statCard("Occupancy", occupancyValue));
        stats.add(Ui.statCard("ADR", adrValue));
        stats.add(Ui.statCard("RevPAR", revparValue));
        stats.add(Ui.statCard("Room-nights sold", nightsValue));
        stats.add(Ui.statCard("Cancellations", cancellationsValue));
        stats.add(Ui.statCard("Reservations", reservationsValue));
        return stats;
    }

    /** The service treats the end as exclusive, so the picked end day is included in full. */
    private LocalDate rangeEnd() {
        LocalDate to = toPicker.getDate();
        return to == null ? null : to.plusDays(1);
    }

    @Override
    public void onShown() {
        generate();
    }

    private void generate() {
        LocalDate from = fromPicker.getDate();
        LocalDate to = rangeEnd();
        Async.run(generateButton, () -> services.reports().generate(actor, from, to), this::render);
    }

    private void render(ReportSummary summary) {
        occupancyValue.setText(summary.occupancyPercent().toPlainString() + "%");
        adrValue.setText(Ui.money(summary.adr()));
        revparValue.setText(Ui.money(summary.revpar()));
        nightsValue.setText(Integer.toString(summary.roomNightsSold()));
        cancellationsValue.setText(Integer.toString(summary.cancellations()));
        reservationsValue.setText(Integer.toString(summary.reservationCount()));

        List<Map.Entry<String, BigDecimal>> revenue = new ArrayList<>(
                summary.revenueByRoomType().entrySet());
        revenue.sort(Comparator.comparing(Map.Entry<String, BigDecimal>::getKey));
        revenueModel.setRows(revenue);

        List<Map.Entry<String, BigDecimal>> sources = new ArrayList<>(
                summary.revenueBySource().entrySet());
        sources.sort(Comparator.comparing(Map.Entry<String, BigDecimal>::getKey));
        sourceModel.setRows(sources);

        List<Map.Entry<ReservationStatus, Integer>> counts =
                new ArrayList<>(summary.countsByStatus().entrySet());
        counts.sort(Comparator.comparing(Map.Entry<ReservationStatus, Integer>::getKey));
        statusModel.setRows(counts);

        chargesModel.setRows(List.of(
                new ChargeRow("Room revenue", summary.roomRevenue()),
                new ChargeRow("Service charge", summary.serviceChargeCollected()),
                new ChargeRow("Tax", summary.taxCollected()),
                new ChargeRow("Grand total", summary.roomRevenue()
                        .add(summary.serviceChargeCollected()).add(summary.taxCollected()))));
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

    private record ChargeRow(String label, BigDecimal amount) {
    }

    private static final class RevenueTableModel extends AbstractTableModel {

        private static final String[] COLUMNS = {"Room type", "Revenue"};
        private List<Map.Entry<String, BigDecimal>> rows = List.of();

        void setRows(List<Map.Entry<String, BigDecimal>> rows) {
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
            Map.Entry<String, BigDecimal> row = rows.get(rowIndex);
            return columnIndex == 0 ? row.getKey() : row.getValue();
        }
    }

    private static final class SourceTableModel extends AbstractTableModel {

        private static final String[] COLUMNS = {"Source", "Revenue"};
        private List<Map.Entry<String, BigDecimal>> rows = List.of();

        void setRows(List<Map.Entry<String, BigDecimal>> rows) {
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
            Map.Entry<String, BigDecimal> row = rows.get(rowIndex);
            return columnIndex == 0 ? row.getKey().replace('_', ' ') : row.getValue();
        }
    }

    private static final class StatusTableModel extends AbstractTableModel {

        private static final String[] COLUMNS = {"Status", "Reservations"};
        private List<Map.Entry<ReservationStatus, Integer>> rows = List.of();

        void setRows(List<Map.Entry<ReservationStatus, Integer>> rows) {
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
            Map.Entry<ReservationStatus, Integer> row = rows.get(rowIndex);
            return columnIndex == 0 ? row.getKey().name() : row.getValue();
        }
    }

    private static final class ChargesTableModel extends AbstractTableModel {

        private static final String[] COLUMNS = {"Line", "Amount"};
        private List<ChargeRow> rows = List.of();

        void setRows(List<ChargeRow> rows) {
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
            ChargeRow row = rows.get(rowIndex);
            return columnIndex == 0 ? row.label() : row.amount();
        }
    }
}
