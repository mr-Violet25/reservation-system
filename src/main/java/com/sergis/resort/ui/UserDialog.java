package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;

/** Creates a staff account or edits an existing one's name and role. */
public final class UserDialog extends JDialog {

    private final Services services;
    private final User actor;
    private final User existing;
    private final Runnable onSaved;

    private final JTextField usernameField = new JTextField(16);
    private final JTextField fullNameField = new JTextField(20);
    private final JComboBox<Role> roleCombo = new JComboBox<>(Role.values());
    private final JPasswordField passwordField = new JPasswordField(16);
    private final JPasswordField confirmField = new JPasswordField(16);
    private final JButton saveButton = new JButton("Save");

    private UserDialog(Window owner, Services services, User actor, User existing, Runnable onSaved) {
        super(owner, existing == null ? "Add user" : "Edit user " + existing.username(),
                ModalityType.APPLICATION_MODAL);
        this.services = services;
        this.actor = actor;
        this.existing = existing;
        this.onSaved = onSaved;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(14, 18, 6, 18));
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.anchor = GridBagConstraints.WEST;
        constraints.insets = new Insets(0, 0, 10, 10);
        constraints.gridx = 0;
        constraints.gridy = 0;

        if (existing == null) {
            addRow(form, constraints, 0, "Username *", usernameField);
            addRow(form, constraints, 1, "Full name *", fullNameField);
        } else {
            JLabel username = new JLabel(existing.username());
            username.setFont(username.getFont().deriveFont(java.awt.Font.BOLD));
            addRow(form, constraints, 0, "Username", username);
            fullNameField.setText(existing.fullName());
            roleCombo.setSelectedItem(existing.role());
            addRow(form, constraints, 1, "Full name *", fullNameField);
        }

        roleCombo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean selected, boolean focused) {
                super.getListCellRendererComponent(list, value, index, selected, focused);
                if (value instanceof Role role) {
                    setText(roleLabel(role));
                }
                return this;
            }
        });
        addRow(form, constraints, 2, "Role *", roleCombo);

        if (existing == null) {
            addRow(form, constraints, 3, "Password *", passwordField);
            addRow(form, constraints, 4, "Confirm *", confirmField);
        }

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.setOpaque(false);
        JButton cancelButton = new JButton("Cancel");
        cancelButton.addActionListener(e -> dispose());
        saveButton.addActionListener(e -> save());
        buttons.add(cancelButton);
        buttons.add(saveButton);

        form.setOpaque(false);
        getContentPane().setBackground(Theme.SURFACE);
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(Ui.dialogHeader(existing == null ? "Add staff account" : "Edit staff account",
                existing == null ? "Create a login for a team member"
                        : "@" + existing.username()), BorderLayout.NORTH);
        top.add(form, BorderLayout.CENTER);

        setLayout(new BorderLayout());
        add(top, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(saveButton);
        pack();
        setMinimumSize(new Dimension(400, getHeight()));
        setLocationRelativeTo(owner);
        Ui.installEscape(this);
    }

    public static void show(Component parent, Services services, User actor, User existing,
                            Runnable onSaved) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        new UserDialog(owner, services, actor, existing, onSaved).setVisible(true);
    }

    /** "Front desk" rather than "FRONT_DESK". */
    static String roleLabel(Role role) {
        String lower = role.name().toLowerCase().replace('_', ' ');
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private void save() {
        String fullName = fullNameField.getText();
        Role role = (Role) roleCombo.getSelectedItem();

        if (existing == null) {
            String username = usernameField.getText();
            String password = new String(passwordField.getPassword());
            String confirm = new String(confirmField.getPassword());
            if (!password.equals(confirm)) {
                Ui.info(this, "The passwords do not match.");
                return;
            }
            Async.run(saveButton, () -> {
                services.users().create(actor, username, fullName, role, password);
                return null;
            }, ignored -> {
                onSaved.run();
                dispose();
            }, error -> Ui.showError(this, error));
            return;
        }

        Async.run(saveButton, () -> {
            services.users().update(actor, existing.id(), fullName, role);
            return null;
        }, ignored -> {
            onSaved.run();
            dispose();
        }, error -> Ui.showError(this, error));
    }

    private static void addRow(JPanel form, GridBagConstraints constraints, int row,
                               String label, Component field) {
        constraints.gridy = row;
        constraints.gridx = 0;
        form.add(new JLabel(label), constraints);
        constraints.gridx = 1;
        constraints.insets = new Insets(0, 0, 10, 0);
        form.add(field, constraints);
        constraints.insets = new Insets(0, 0, 10, 10);
    }
}
