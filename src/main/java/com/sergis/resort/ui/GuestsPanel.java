package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.Guest;
import com.sergis.resort.model.Permission;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.RowSorter;
import javax.swing.table.TableRowSorter;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/** Guest list with search, add and edit. */
public final class GuestsPanel extends JPanel {

    private final Services services;
    private final User actor;
    private final GuestsTableModel model = new GuestsTableModel();
    private final JTable table = new JTable(model);
    private final JTextField searchField = new JTextField(24);
    private final JButton addButton = new JButton("Add guest");
    private final JButton editButton = new JButton("Edit guest");

    public GuestsPanel(Services services, User actor) {
        this.services = services;
        this.actor = actor;
        setLayout(new BorderLayout(0, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 12, 12, 12));

        Ui.styleTable(table);
        table.setAutoCreateRowSorter(false);
        RowSorter<GuestsTableModel> sorter = new TableRowSorter<>(model);
        table.setRowSorter(sorter);
        int[] widths = {220, 150, 230, 400};
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        toolbar.add(searchField);
        JButton searchButton = new JButton("Search");
        searchButton.addActionListener(e -> refresh());
        toolbar.add(searchButton);

        boolean canManage = actor.role().has(Permission.MANAGE_GUESTS);
        addButton.setVisible(canManage);
        editButton.setVisible(canManage);
        addButton.addActionListener(e -> addGuest());
        editButton.addActionListener(e -> editGuest());
        toolbar.add(addButton);
        toolbar.add(editButton);
        editButton.setEnabled(false);

        add(toolbar, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);

        searchField.addActionListener(e -> refresh());
        table.getSelectionModel().addListSelectionListener(e -> updateButtons());
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && canManage) {
                    editGuest();
                }
            }
        });

        setPreferredSize(new Dimension(900, 560));
        refresh();
    }

    private void refresh() {
        Async.run(this, () -> services.guests().search(actor, searchField.getText()),
                guests -> {
                    model.setRows(guests);
                    updateButtons();
                });
    }

    private void addGuest() {
        Guest created = GuestDialog.show(this, services, actor, null);
        if (created != null) {
            refresh();
        }
    }

    private void editGuest() {
        Guest selected = selectedGuest();
        if (selected == null) {
            return;
        }
        Guest saved = GuestDialog.show(this, services, actor, selected);
        if (saved != null) {
            refresh();
        }
    }

    private Guest selectedGuest() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            return null;
        }
        return model.get(table.convertRowIndexToModel(viewRow));
    }

    private void updateButtons() {
        editButton.setEnabled(selectedGuest() != null);
    }
}
