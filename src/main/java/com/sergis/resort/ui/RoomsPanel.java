package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.Permission;
import com.sergis.resort.model.Room;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/** Room list. Managers and Admins can add, edit and deactivate rooms. */
public final class RoomsPanel extends JPanel implements Refreshable {

    private final Services services;
    private final User actor;
    private final RoomsTableModel model = new RoomsTableModel();
    private final JTable table = new JTable(model);
    private final JButton addButton = Ui.primary("Add room");
    private final JButton editButton = new JButton("Edit room");
    private final JButton toggleButton = new JButton("Deactivate");
    private final JButton blockButton = new JButton("Block dates…");
    private final JButton ratesButton = new JButton("Seasonal rates…");
    private final JLabel countLabel = Ui.pageSubtitle("Loading rooms…");

    public RoomsPanel(Services services, User actor) {
        this.services = services;
        this.actor = actor;
        setLayout(new BorderLayout(0, 14));
        setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));

        Ui.styleTable(table);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        int[] widths = {200, 200, 90, 130, 110};
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }
        table.getColumnModel().getColumn(3).setCellRenderer(Ui.moneyRenderer());
        for (int column : new int[] {0, 1, 4}) {
            table.getColumnModel().getColumn(column).setCellRenderer(Ui.paddedTextRenderer());
        }

        boolean canManage = actor.role().has(Permission.MANAGE_ROOMS);
        addButton.setVisible(canManage);
        editButton.setVisible(canManage);
        toggleButton.setVisible(canManage);
        blockButton.setVisible(canManage);
        ratesButton.setVisible(canManage);
        addButton.addActionListener(e -> addRoom());
        editButton.addActionListener(e -> editRoom());
        toggleButton.addActionListener(e -> toggleActive());
        blockButton.addActionListener(e -> RoomBlocksDialog.show(this, services, actor, this::refresh));
        ratesButton.addActionListener(e -> RateRulesDialog.show(this, services, actor));
        JButton refreshButton = new JButton("Refresh");
        refreshButton.addActionListener(e -> refresh());

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(ratesButton);
        actions.add(blockButton);
        actions.add(toggleButton);
        actions.add(editButton);
        actions.add(refreshButton);
        actions.add(addButton);

        JPanel text = new JPanel();
        text.setLayout(new javax.swing.BoxLayout(text, javax.swing.BoxLayout.Y_AXIS));
        text.setOpaque(false);
        text.add(Ui.pageTitle("Rooms & cottages"));
        text.add(javax.swing.Box.createVerticalStrut(3));
        text.add(countLabel);

        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setOpaque(false);
        header.add(text, BorderLayout.WEST);
        header.add(actions, BorderLayout.EAST);

        add(header, BorderLayout.NORTH);
        add(Ui.card(Ui.tableScroll(table)), BorderLayout.CENTER);

        table.getSelectionModel().addListSelectionListener(e -> updateButtons());
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && canManage) {
                    editRoom();
                }
            }
        });

        setPreferredSize(new Dimension(900, 560));
        refresh();
    }

    @Override
    public void onShown() {
        refresh();
    }

    private void refresh() {
        Async.runQuietly(() -> services.rooms().list(actor), rooms -> {
            model.setRows(rooms);
            long active = rooms.stream().filter(Room::active).count();
            countLabel.setText(rooms.size() + (rooms.size() == 1 ? " room" : " rooms")
                    + "  ·  " + active + " active");
            if (!rooms.isEmpty() && table.getSelectedRow() < 0) {
                table.setRowSelectionInterval(0, 0);
            }
            updateButtons();
        }, error -> {
        });
    }

    private void addRoom() {
        Room created = RoomDialog.show(this, services, actor, null);
        if (created != null) {
            refresh();
        }
    }

    private void editRoom() {
        Room room = selectedRoom();
        if (room == null) {
            return;
        }
        Room saved = RoomDialog.show(this, services, actor, room);
        if (saved != null) {
            refresh();
        }
    }

    private void toggleActive() {
        Room room = selectedRoom();
        if (room == null) {
            return;
        }
        boolean target = !room.active();
        String question = target
                ? "Make " + room.name() + " bookable again?"
                : "Deactivate " + room.name() + "? Rooms with upcoming reservations cannot be deactivated.";
        if (!Ui.confirm(this, question, target ? "Activate room" : "Deactivate room")) {
            return;
        }
        Async.run(this, () -> {
            services.rooms().setActive(actor, room.id(), target);
            return null;
        }, ignored -> refresh());
    }

    private Room selectedRoom() {
        int viewRow = table.getSelectedRow();
        return viewRow < 0 ? null : model.get(table.convertRowIndexToModel(viewRow));
    }

    private void updateButtons() {
        Room room = selectedRoom();
        editButton.setEnabled(room != null);
        toggleButton.setEnabled(room != null);
        toggleButton.setText(room != null && !room.active() ? "Activate" : "Deactivate");
    }
}
