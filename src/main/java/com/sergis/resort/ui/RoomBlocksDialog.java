package com.sergis.resort.ui;

import com.github.lgooddatepicker.components.DatePicker;
import com.github.lgooddatepicker.components.DatePickerSettings;
import com.sergis.resort.Services;
import com.sergis.resort.model.Room;
import com.sergis.resort.model.RoomBlock;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.time.LocalDate;
import java.util.List;

/**
 * Takes a room out of service for dates instead of deactivating it forever. The service
 * refuses a block that runs into a guest's stay, so nobody is moved out silently.
 */
public final class RoomBlocksDialog extends JDialog {

    private final Services services;
    private final User actor;
    private final Runnable onChanged;

    private final JComboBox<Room> roomCombo = new JComboBox<>();
    private final DatePicker fromPicker;
    private final DatePicker toPicker;
    private final JTextField reasonField = new JTextField(22);
    private final JButton addButton = Ui.primary("Block dates");
    private final JButton removeButton = new JButton("Remove block");
    private final BlockTableModel model = new BlockTableModel();
    private final JTable table = new JTable(model);

    private RoomBlocksDialog(Window owner, Services services, User actor, Runnable onChanged) {
        super(owner, "Room maintenance blocks", ModalityType.APPLICATION_MODAL);
        this.services = services;
        this.actor = actor;
        this.onChanged = onChanged;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        fromPicker = datePicker();
        toPicker = datePicker();
        fromPicker.setDate(LocalDate.now());
        toPicker.setDate(LocalDate.now().plusDays(1));

        buildUi();
        Ui.installEscape(this);
        loadRooms();
        refresh();
        pack();
        setMinimumSize(new Dimension(720, 460));
        setLocationRelativeTo(owner);
    }

    public static void show(Component parent, Services services, User actor, Runnable onChanged) {
        Window owner = parent == null ? null : javax.swing.SwingUtilities.getWindowAncestor(parent);
        new RoomBlocksDialog(owner, services, actor, onChanged).setVisible(true);
    }

    private void buildUi() {
        JPanel form = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        form.setOpaque(false);
        roomCombo.setPreferredSize(new Dimension(180, 28));
        form.add(new JLabel("Room"));
        form.add(roomCombo);
        form.add(new JLabel("From"));
        form.add(fromPicker);
        form.add(new JLabel("To"));
        form.add(toPicker);
        form.add(new JLabel("Reason"));
        form.add(reasonField);
        form.add(addButton);

        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(Ui.dialogHeader("Maintenance blocks",
                "Close a room for dates without deactivating it or hiding it from the website."),
                BorderLayout.NORTH);
        JPanel formCard = Ui.card(form);
        formCard.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        north.add(formCard, BorderLayout.CENTER);

        Ui.styleTable(table);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        int[] widths = {150, 110, 110, 260, 110};
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }
        for (int column : new int[] {0, 1, 2, 3, 4}) {
            table.getColumnModel().getColumn(column).setCellRenderer(Ui.paddedTextRenderer());
        }

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        footer.setOpaque(false);
        JButton close = new JButton("Close");
        close.addActionListener(e -> dispose());
        footer.add(removeButton);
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

        addButton.addActionListener(e -> addBlock());
        removeButton.addActionListener(e -> removeBlock());
        table.getSelectionModel().addListSelectionListener(e ->
                removeButton.setEnabled(table.getSelectedRow() >= 0));
        removeButton.setEnabled(false);
        reasonField.addActionListener(e -> addBlock());
    }

    private void loadRooms() {
        Async.run(roomCombo, () -> services.rooms().listActive(actor), rooms -> {
            roomCombo.removeAllItems();
            rooms.forEach(roomCombo::addItem);
            roomCombo.setRenderer(new javax.swing.DefaultListCellRenderer() {
                @Override
                public Component getListCellRendererComponent(javax.swing.JList<?> list,
                                                              Object value, int index,
                                                              boolean selected, boolean focused) {
                    super.getListCellRendererComponent(list, value, index, selected, focused);
                    if (value instanceof Room room) {
                        setText(room.name());
                    }
                    return this;
                }
            });
        });
    }

    private void refresh() {
        Async.run(table, () -> services.roomBlocks().upcoming(actor), blocks -> {
            model.setRows(blocks);
            removeButton.setEnabled(false);
        });
    }

    private void addBlock() {
        Room room = (Room) roomCombo.getSelectedItem();
        if (room == null) {
            Ui.info(this, "Add a room first.");
            return;
        }
        LocalDate from = fromPicker.getDate();
        LocalDate to = toPicker.getDate();
        Async.run(addButton, () -> services.roomBlocks().create(actor, room.id(), from, to,
                reasonField.getText()), block -> {
            reasonField.setText("");
            refresh();
            if (onChanged != null) {
                onChanged.run();
            }
        });
    }

    private void removeBlock() {
        int row = table.getSelectedRow();
        if (row < 0) {
            return;
        }
        RoomBlock block = model.get(table.convertRowIndexToModel(row));
        if (!Ui.confirm(this, "Make " + block.roomName() + " bookable again for "
                + Ui.date(block.startDate()) + " to " + Ui.date(block.endDate()) + "?", "Remove block")) {
            return;
        }
        Async.run(removeButton, () -> {
            services.roomBlocks().remove(actor, block.id());
            return null;
        }, ignored -> {
            refresh();
            if (onChanged != null) {
                onChanged.run();
            }
        });
    }

    private static DatePicker datePicker() {
        DatePickerSettings settings = new DatePickerSettings();
        settings.setFormatForDatesCommonEra("MMM d, yyyy");
        settings.setFormatForDatesBeforeCommonEra("MMM d, yyyy");
        DatePicker picker = new DatePicker(settings);
        picker.setPreferredSize(new Dimension(150, 28));
        return picker;
    }

    private static final class BlockTableModel extends AbstractTableModel {

        private static final String[] COLUMNS = {"Room", "From", "To", "Reason", "Added by"};
        private List<RoomBlock> rows = List.of();

        void setRows(List<RoomBlock> rows) {
            this.rows = List.copyOf(rows);
            fireTableDataChanged();
        }

        RoomBlock get(int index) {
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
            RoomBlock block = rows.get(rowIndex);
            return switch (columnIndex) {
                case 0 -> block.roomName();
                case 1 -> Ui.date(block.startDate());
                case 2 -> Ui.date(block.endDate());
                case 3 -> block.reason();
                default -> block.createdBy() == null ? "—" : block.createdBy();
            };
        }
    }
}
