package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.Guest;
import com.sergis.resort.model.Permission;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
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
public final class GuestsPanel extends JPanel implements Refreshable {

    private final Services services;
    private final User actor;
    private final GuestsTableModel model = new GuestsTableModel();
    private final JTable table = new JTable(model);
    private final JTextField searchField = new JTextField(24);
    private final JButton addButton = Ui.primary("Add guest");
    private final JButton editButton = new JButton("Edit guest");
    private final JLabel countLabel = Ui.pageSubtitle("Loading guests…");
    private final GuestHistoryTableModel historyModel = new GuestHistoryTableModel();
    private final JTable historyTable = new JTable(historyModel);
    private final JLabel historyTitle = new JLabel("Reservations");
    private int historyGeneration;

    public GuestsPanel(Services services, User actor) {
        this.services = services;
        this.actor = actor;
        setLayout(new BorderLayout(0, 14));
        setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));

        Ui.styleTable(table);
        table.setAutoCreateRowSorter(false);
        RowSorter<GuestsTableModel> sorter = new TableRowSorter<>(model);
        table.setRowSorter(sorter);
        int[] widths = {220, 150, 230, 400};
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }

        boolean canManage = actor.role().has(Permission.MANAGE_GUESTS);
        addButton.setVisible(canManage);
        editButton.setVisible(canManage);
        addButton.addActionListener(e -> addGuest());
        editButton.addActionListener(e -> editGuest());
        editButton.setEnabled(false);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(editButton);
        actions.add(addButton);

        JPanel text = new JPanel();
        text.setLayout(new javax.swing.BoxLayout(text, javax.swing.BoxLayout.Y_AXIS));
        text.setOpaque(false);
        text.add(Ui.pageTitle("Guests"));
        text.add(javax.swing.Box.createVerticalStrut(3));
        text.add(countLabel);

        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setOpaque(false);
        header.add(text, BorderLayout.WEST);
        header.add(actions, BorderLayout.EAST);

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        toolbar.setOpaque(false);
        searchField.setPreferredSize(new Dimension(280, 30));
        Ui.placeholder(searchField, "Name, phone or email");
        toolbar.add(searchField);
        JButton searchButton = new JButton("Search");
        searchButton.addActionListener(e -> refresh());
        toolbar.add(searchButton);

        JPanel top = new JPanel();
        top.setLayout(new javax.swing.BoxLayout(top, javax.swing.BoxLayout.Y_AXIS));
        top.setOpaque(false);
        top.add(header);
        top.add(javax.swing.Box.createVerticalStrut(14));
        top.add(Ui.card(toolbar));

        add(top, BorderLayout.NORTH);
        add(buildContent(), BorderLayout.CENTER);

        searchField.addActionListener(e -> refresh());
        table.getSelectionModel().addListSelectionListener(e -> {
            updateButtons();
            loadHistory(selectedGuest());
        });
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

    /** The guest list on top, that guest's booking history underneath. */
    private JSplitPane buildContent() {
        Ui.styleTable(historyTable);
        historyTable.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        int[] widths = {150, 140, 140, 70, 120, 120};
        for (int column = 0; column < widths.length; column++) {
            historyTable.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }
        historyTable.getColumnModel().getColumn(4).setCellRenderer(Ui.moneyRenderer());
        for (int column : new int[] {0, 5}) {
            historyTable.getColumnModel().getColumn(column).setCellRenderer(Ui.paddedTextRenderer());
        }

        historyTitle.setFont(Theme.font(java.awt.Font.BOLD, 11));
        historyTitle.setForeground(Theme.MUTED);

        JPanel tableCard = Ui.card(Ui.tableScroll(table));
        JPanel historyCard = Ui.card(historyTitle, Ui.tableScroll(historyTable));

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tableCard, historyCard);
        split.setResizeWeight(0.6);
        split.setDividerLocation(300);
        split.setBorder(BorderFactory.createEmptyBorder());
        split.setOpaque(false);
        return split;
    }

    private void loadHistory(Guest guest) {
        int generation = ++historyGeneration;
        if (guest == null) {
            historyModel.clear();
            historyTitle.setText("Reservations");
            return;
        }
        historyTitle.setText("Reservations for " + guest.fullName());
        Async.runQuietly(() -> services.reservations().history(actor, guest.id()), rows -> {
            if (generation != historyGeneration) {
                return; // The user picked another guest while this was loading.
            }
            historyModel.setRows(rows);
            historyTitle.setText("Reservations for " + guest.fullName()
                    + (rows.isEmpty() ? "  ·  none yet" : "  ·  " + rows.size()));
        }, error -> {
            if (generation == historyGeneration) {
                historyModel.clear();
                historyTitle.setText("Reservations for " + guest.fullName());
                Ui.showError(this, error);
            }
        });
    }

    @Override
    public void onShown() {
        refresh();
    }

    private void refresh() {
        Async.runQuietly(() -> services.guests().search(actor, searchField.getText()),
                guests -> {
                    model.setRows(guests);
                    countLabel.setText(guests.isEmpty() ? "No guests found"
                            : guests.size() + (guests.size() == 1 ? " guest" : " guests"));
                    if (!guests.isEmpty() && table.getSelectedRow() < 0) {
                        table.setRowSelectionInterval(0, 0);
                    }
                    updateButtons();
                },
                error -> {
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
