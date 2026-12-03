package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.HousekeepingStatus;
import com.sergis.resort.model.User;
import com.sergis.resort.service.HousekeepingService.RoomReadiness;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.util.List;

/**
 * Room readiness for the front desk. At a noon checkout and a 2pm check-in this is the
 * question the desk asks most often, so it lives one click from Today.
 */
public final class HousekeepingDialog extends JDialog {

    private final Services services;
    private final User actor;
    private final ReadinessTableModel model = new ReadinessTableModel();
    private final JTable table = new JTable(model);
    private final JComboBox<HousekeepingStatus> statusCombo =
            new JComboBox<>(HousekeepingStatus.values());
    private final JButton applyButton = Ui.primary("Update room");
    private final JLabel countLabel = Ui.pageSubtitle("Loading rooms…");

    private HousekeepingDialog(Window owner, Services services, User actor) {
        super(owner, "Housekeeping", ModalityType.APPLICATION_MODAL);
        this.services = services;
        this.actor = actor;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        Ui.styleTable(table);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        int[] widths = {220, 180, 160};
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
            table.getColumnModel().getColumn(column).setCellRenderer(Ui.paddedTextRenderer());
        }
        statusCombo.setPreferredSize(new Dimension(170, 28));
        statusCombo.setRenderer(new javax.swing.DefaultListCellRenderer() {
            @Override
            public java.awt.Component getListCellRendererComponent(javax.swing.JList<?> list,
                                                                   Object value, int index,
                                                                   boolean selected,
                                                                   boolean focused) {
                super.getListCellRendererComponent(list, value, index, selected, focused);
                if (value instanceof HousekeepingStatus status) {
                    setText(status.label());
                }
                return this;
            }
        });

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        JButton refresh = new JButton("Refresh");
        actions.add(statusCombo);
        actions.add(applyButton);
        actions.add(refresh);
        actions.add(countLabel);

        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(Ui.dialogHeader("Housekeeping",
                "Mark each room clean, waiting to be cleaned, inspected or out of order."),
                BorderLayout.NORTH);
        JPanel actionCard = Ui.card(actions);
        actionCard.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        north.add(actionCard, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        footer.setOpaque(false);
        JButton close = new JButton("Close");
        close.addActionListener(e -> dispose());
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

        refresh.addActionListener(e -> refresh());
        applyButton.addActionListener(e -> apply());
        table.getSelectionModel().addListSelectionListener(e -> syncCombo());
        Ui.installEscape(this);

        refresh();
        pack();
        setMinimumSize(new Dimension(660, 460));
        setLocationRelativeTo(owner);
    }

    public static void show(java.awt.Component parent, Services services, User actor) {
        Window owner = parent == null ? null : javax.swing.SwingUtilities.getWindowAncestor(parent);
        new HousekeepingDialog(owner, services, actor).setVisible(true);
    }

    private void refresh() {
        Async.run(table, () -> services.housekeeping().list(actor), rooms -> {
            model.setRows(rooms);
            long ready = rooms.stream()
                    .filter(room -> room.status() == HousekeepingStatus.CLEAN
                            || room.status() == HousekeepingStatus.INSPECTED)
                    .count();
            countLabel.setText(ready + " of " + rooms.size() + " rooms ready");
            applyButton.setEnabled(false);
        });
    }

    private void syncCombo() {
        int row = table.getSelectedRow();
        if (row < 0) {
            applyButton.setEnabled(false);
            return;
        }
        RoomReadiness room = model.get(table.convertRowIndexToModel(row));
        statusCombo.setSelectedItem(room.status());
        applyButton.setEnabled(true);
    }

    private void apply() {
        int row = table.getSelectedRow();
        if (row < 0) {
            return;
        }
        RoomReadiness room = model.get(table.convertRowIndexToModel(row));
        HousekeepingStatus status = (HousekeepingStatus) statusCombo.getSelectedItem();
        Async.run(applyButton, () -> {
            services.housekeeping().setStatus(actor, room.roomId(), status);
            return null;
        }, ignored -> refresh());
    }

    private static final class ReadinessTableModel extends AbstractTableModel {

        private static final String[] COLUMNS = {"Room", "Type", "Status"};
        private List<RoomReadiness> rows = List.of();

        void setRows(List<RoomReadiness> rows) {
            this.rows = List.copyOf(rows);
            fireTableDataChanged();
        }

        RoomReadiness get(int index) {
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
            RoomReadiness room = rows.get(rowIndex);
            return switch (columnIndex) {
                case 0 -> room.roomName();
                case 1 -> room.roomType();
                default -> room.status().label();
            };
        }
    }
}
