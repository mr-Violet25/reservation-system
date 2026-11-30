package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import java.awt.BorderLayout;
import java.awt.FlowLayout;

/** Staff accounts: add, edit role, reset password, activate or deactivate. */
public final class UsersPanel extends JPanel {

    private final Services services;
    private final User actor;

    private final UsersTableModel model = new UsersTableModel();
    private final JTable table = new JTable(model);
    private final JButton editButton = new JButton("Edit");
    private final JButton resetButton = new JButton("Reset password");
    private final JButton activeButton = new JButton("Deactivate");

    public UsersPanel(Services services, User actor) {
        this.services = services;
        this.actor = actor;
        setLayout(new BorderLayout(0, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 12, 12, 12));

        Ui.styleTable(table);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        int[] widths = {150, 220, 130, 80, 170};
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }
        table.getSelectionModel().addListSelectionListener(e -> updateButtons());

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        JButton addButton = new JButton("Add user");
        addButton.addActionListener(e -> addUser());
        editButton.addActionListener(e -> editUser());
        resetButton.addActionListener(e -> resetPassword());
        activeButton.addActionListener(e -> toggleActive());
        JButton refreshButton = new JButton("Refresh");
        refreshButton.addActionListener(e -> refresh());
        toolbar.add(addButton);
        toolbar.add(editButton);
        toolbar.add(resetButton);
        toolbar.add(activeButton);
        toolbar.add(Box.createHorizontalStrut(10));
        toolbar.add(refreshButton);

        add(toolbar, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(hint(), BorderLayout.SOUTH);

        updateButtons();
        refresh();
    }

    private JPanel hint() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.X_AXIS));
        JLabel label = new JLabel("Accounts are deactivated, never deleted, so the audit trail stays intact.");
        label.setForeground(java.awt.SystemColor.textInactiveText);
        panel.add(label);
        panel.add(Box.createHorizontalGlue());
        return panel;
    }

    private void refresh() {
        Async.run(this, () -> services.users().list(actor), model::setRows);
    }

    private void addUser() {
        UserDialog.show(this, services, actor, null, this::refresh);
    }

    private void editUser() {
        User selected = selected();
        if (selected != null) {
            UserDialog.show(this, services, actor, selected, this::refresh);
        }
    }

    private void resetPassword() {
        User selected = selected();
        if (selected == null) {
            return;
        }
        JPasswordField password = new JPasswordField(16);
        JPasswordField confirm = new JPasswordField(16);
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.add(new JLabel("New password for " + selected.username() + " (at least 8 characters)"));
        panel.add(password);
        panel.add(Box.createVerticalStrut(6));
        panel.add(new JLabel("Confirm new password"));
        panel.add(confirm);
        int choice = JOptionPane.showConfirmDialog(this, panel, "Reset password",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) {
            return;
        }
        if (!java.util.Arrays.equals(password.getPassword(), confirm.getPassword())) {
            Ui.info(this, "The passwords do not match.");
            return;
        }
        String newPassword = new String(password.getPassword());
        Async.run(this, () -> {
            services.users().resetPassword(actor, selected.id(), newPassword);
            return null;
        }, ignored -> Ui.info(this, "Password reset for " + selected.username() + "."));
    }

    private void toggleActive() {
        User selected = selected();
        if (selected == null) {
            return;
        }
        boolean activate = !selected.active();
        String message = activate
                ? "Reactivate " + selected.username() + "?"
                : "Deactivate " + selected.username() + "? They will no longer be able to sign in.";
        if (!Ui.confirm(this, message, activate ? "Activate user" : "Deactivate user")) {
            return;
        }
        Async.run(this, () -> {
            services.users().setActive(actor, selected.id(), activate);
            return null;
        }, ignored -> refresh());
    }

    private User selected() {
        int row = table.getSelectedRow();
        return row < 0 ? null : model.get(table.convertRowIndexToModel(row));
    }

    private void updateButtons() {
        User selected = selected();
        editButton.setEnabled(selected != null);
        resetButton.setEnabled(selected != null && selected.id() != actor.id());
        activeButton.setEnabled(selected != null && selected.id() != actor.id());
        activeButton.setText(selected != null && selected.active() ? "Deactivate" : "Activate");
    }
}
