package com.sergis.resort.ui;

import com.github.lgooddatepicker.components.DatePicker;
import com.github.lgooddatepicker.components.DatePickerSettings;
import com.sergis.resort.Services;
import com.sergis.resort.model.RateRule;
import com.sergis.resort.model.Room;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Seasonal, holiday and promotional pricing. A negative adjustment is a promo; a positive
 * one is a peak surcharge. Existing bookings keep the price they were sold at.
 */
public final class RateRulesDialog extends JDialog {

    private final Services services;
    private final User actor;

    private final JTextField nameField = new JTextField(14);
    private final JComboBox<Scope> scopeCombo = new JComboBox<>();
    private final DatePicker fromPicker;
    private final DatePicker toPicker;
    private final JTextField adjustmentField = new JTextField(6);
    private final JButton addButton = Ui.primary("Add rule");
    private final JButton deleteButton = new JButton("Delete rule");
    private final RuleTableModel model = new RuleTableModel();
    private final JTable table = new JTable(model);

    private RateRulesDialog(Window owner, Services services, User actor) {
        super(owner, "Seasonal and promotional rates", ModalityType.APPLICATION_MODAL);
        this.services = services;
        this.actor = actor;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        fromPicker = datePicker();
        toPicker = datePicker();
        fromPicker.setDate(LocalDate.now());
        toPicker.setDate(LocalDate.now().plusDays(1));

        buildUi();
        Ui.installEscape(this);
        loadScope();
        refresh();
        pack();
        setMinimumSize(new Dimension(780, 470));
        setLocationRelativeTo(owner);
    }

    public static void show(Component parent, Services services, User actor) {
        Window owner = parent == null ? null : javax.swing.SwingUtilities.getWindowAncestor(parent);
        new RateRulesDialog(owner, services, actor).setVisible(true);
    }

    private void buildUi() {
        JPanel form = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        form.setOpaque(false);
        form.add(new JLabel("Name"));
        form.add(nameField);
        form.add(new JLabel("Applies to"));
        scopeCombo.setPreferredSize(new Dimension(150, 28));
        form.add(scopeCombo);
        form.add(new JLabel("From"));
        form.add(fromPicker);
        form.add(new JLabel("To"));
        form.add(toPicker);
        form.add(new JLabel("Adjust"));
        adjustmentField.setToolTipText("+15 for a 15% peak surcharge, -10 for a 10% promo");
        form.add(adjustmentField);
        form.add(new JLabel("%"));
        form.add(addButton);

        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(Ui.dialogHeader("Seasonal rates",
                "Peak, holiday and promo adjustments. The most specific rule prices each night."),
                BorderLayout.NORTH);
        JPanel formCard = Ui.card(form);
        formCard.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        north.add(formCard, BorderLayout.CENTER);

        Ui.styleTable(table);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        int[] widths = {180, 150, 110, 110, 100, 90};
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }
        for (int column : new int[] {0, 1, 2, 3, 4, 5}) {
            table.getColumnModel().getColumn(column).setCellRenderer(Ui.paddedTextRenderer());
        }

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        footer.setOpaque(false);
        JButton close = new JButton("Close");
        close.addActionListener(e -> dispose());
        footer.add(deleteButton);
        footer.add(close);

        JPanel south = new JPanel(new BorderLayout());
        south.setOpaque(false);
        south.setBorder(BorderFactory.createEmptyBorder(10, 14, 12, 14));
        south.add(footer, BorderLayout.EAST);

        getContentPane().setBackground(Theme.CANVAS);
        setLayout(new BorderLayout(0, 10));
        add(north, BorderLayout.NORTH);
        add(Ui.card(Ui.tableScroll(table)), BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);

        addButton.addActionListener(e -> addRule());
        deleteButton.addActionListener(e -> deleteRule());
        table.getSelectionModel().addListSelectionListener(e ->
                deleteButton.setEnabled(table.getSelectedRow() >= 0));
        deleteButton.setEnabled(false);
        scopeCombo.setRenderer(new javax.swing.DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(javax.swing.JList<?> list, Object value,
                                                          int index, boolean selected,
                                                          boolean focused) {
                super.getListCellRendererComponent(list, value, index, selected, focused);
                if (value instanceof Scope scope) {
                    setText(scope.name());
                }
                return this;
            }
        });
    }

    private void loadScope() {
        scopeCombo.addItem(new Scope(null, "All rooms"));
        Async.run(scopeCombo, () -> services.rooms().listActive(actor), rooms -> {
            for (Room room : rooms) {
                scopeCombo.addItem(new Scope(room.id(), room.name()));
            }
        });
    }

    private void refresh() {
        Async.run(table, () -> services.rooms().rateRules(actor), rules -> {
            model.setRows(rules);
            deleteButton.setEnabled(false);
        });
    }

    private void addRule() {
        Scope scope = (Scope) scopeCombo.getSelectedItem();
        BigDecimal adjustment;
        try {
            adjustment = Ui.parseMoney(adjustmentField.getText());
        } catch (NumberFormatException e) {
            Ui.info(this, "Enter the adjustment as a number, for example 15 or -10.");
            return;
        }
        Async.run(addButton, () -> services.rooms().createRateRule(actor, nameField.getText(),
                scope == null ? null : scope.roomId(), fromPicker.getDate(), toPicker.getDate(),
                adjustment), rule -> {
            nameField.setText("");
            adjustmentField.setText("");
            refresh();
        });
    }

    private void deleteRule() {
        int row = table.getSelectedRow();
        if (row < 0) {
            return;
        }
        RateRule rule = model.get(table.convertRowIndexToModel(row));
        if (!Ui.confirm(this, "Delete the rate rule \"" + rule.name() + "\"? "
                + "Bookings already made keep their price.", "Delete rule")) {
            return;
        }
        Async.run(deleteButton, () -> {
            services.rooms().deleteRateRule(actor, rule.id());
            return null;
        }, ignored -> refresh());
    }

    private static DatePicker datePicker() {
        DatePickerSettings settings = new DatePickerSettings();
        settings.setFormatForDatesCommonEra("MMM d, yyyy");
        settings.setFormatForDatesBeforeCommonEra("MMM d, yyyy");
        DatePicker picker = new DatePicker(settings);
        picker.setPreferredSize(new Dimension(140, 28));
        return picker;
    }

    private record Scope(Integer roomId, String name) {
    }

    private static final class RuleTableModel extends AbstractTableModel {

        private static final String[] COLUMNS = {"Rule", "Scope", "From", "To", "Adjustment", "Active"};
        private List<RateRule> rows = List.of();

        void setRows(List<RateRule> rows) {
            this.rows = List.copyOf(rows);
            fireTableDataChanged();
        }

        RateRule get(int index) {
            return rows.get(index);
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
            RateRule rule = rows.get(rowIndex);
            return switch (columnIndex) {
                case 0 -> rule.name();
                case 1 -> rule.scopeLabel();
                case 2 -> Ui.date(rule.startDate());
                case 3 -> Ui.date(rule.endDate());
                case 4 -> rule.adjustmentLabel();
                default -> rule.active() ? "Yes" : "No";
            };
        }
    }
}
