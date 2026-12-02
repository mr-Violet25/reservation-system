package com.sergis.resort.ui;

import com.sergis.resort.service.AuthService;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.SystemColor;
import java.awt.Window;
import java.util.Arrays;

/**
 * Shown only when the users table is empty. There is no default account anywhere, so this is
 * the one way to create the first administrator.
 */
public final class FirstRunSetupDialog extends JDialog {

    private final AuthService auth;
    private final JTextField usernameField = new JTextField(20);
    private final JTextField fullNameField = new JTextField(20);
    private final JPasswordField passwordField = new JPasswordField(20);
    private final JPasswordField confirmField = new JPasswordField(20);
    private final JButton createButton = new JButton("Create administrator");
    private boolean created;

    private FirstRunSetupDialog(Window owner, AuthService auth) {
        super(owner, "First-time setup", ModalityType.APPLICATION_MODAL);
        this.auth = auth;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setIconImage(Brand.appIcon());

        getContentPane().setBackground(Theme.SURFACE);
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        form.setBorder(BorderFactory.createEmptyBorder(18, 24, 10, 24));
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.anchor = GridBagConstraints.WEST;
        constraints.insets = new Insets(0, 0, 10, 12);
        constraints.gridx = 0;
        constraints.gridy = 0;
        constraints.gridwidth = 2;

        JPanel heading = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        heading.setOpaque(false);
        heading.add(new JLabel(Brand.mark(32)));
        JLabel title = new JLabel("Create the first administrator");
        title.setFont(Theme.font(Font.BOLD, 20));
        title.setForeground(Theme.TEXT);
        heading.add(title);
        form.add(heading, constraints);

        constraints.gridy = 1;
        JLabel hint = new JLabel("<html>No accounts exist yet. This account gets every permission,<br>"
                + "so use a real password you will remember.</html>");
        hint.setForeground(Theme.MUTED);
        form.add(hint, constraints);

        constraints.gridwidth = 1;
        addRow(form, constraints, 2, "Username", usernameField);
        addRow(form, constraints, 3, "Full name", fullNameField);
        addRow(form, constraints, 4, "Password", passwordField);
        addRow(form, constraints, 5, "Confirm password", confirmField);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.setOpaque(false);
        JButton cancelButton = new JButton("Quit");
        cancelButton.addActionListener(e -> dispose());
        createButton.addActionListener(e -> create());
        buttons.add(cancelButton);
        buttons.add(createButton);

        setLayout(new BorderLayout());
        add(form, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(createButton);
        setResizable(false);
        pack();
        setLocationRelativeTo(owner);
    }

    /** @return true when the administrator was created */
    public static boolean show(Component parent, AuthService auth) {
        Window owner = parent == null ? null : javax.swing.SwingUtilities.getWindowAncestor(parent);
        FirstRunSetupDialog dialog = new FirstRunSetupDialog(owner, auth);
        dialog.setVisible(true);
        return dialog.created;
    }

    private void create() {
        String username = usernameField.getText().trim();
        String fullName = fullNameField.getText().trim();
        char[] password = passwordField.getPassword();
        char[] confirm = confirmField.getPassword();

        if (username.isEmpty() || fullName.isEmpty() || password.length == 0) {
            Ui.info(this, "Fill in every field.");
            return;
        }
        if (!Arrays.equals(password, confirm)) {
            Ui.info(this, "The passwords do not match.");
            return;
        }

        String plainPassword = new String(password);
        Arrays.fill(password, '\0');
        Arrays.fill(confirm, '\0');
        Async.run(createButton, () -> auth.createFirstAdmin(username, fullName, plainPassword), admin -> {
            created = true;
            Ui.info(this, "Administrator " + admin.username() + " is ready. Please sign in.");
            dispose();
        });
    }

    private static void addRow(JPanel form, GridBagConstraints constraints, int row,
                               String label, Component field) {
        constraints.gridy = row;
        constraints.gridx = 0;
        form.add(new JLabel(label), constraints);
        constraints.gridx = 1;
        constraints.insets = new Insets(0, 0, 10, 0);
        field.setPreferredSize(new Dimension(260, field.getPreferredSize().height));
        form.add(field, constraints);
        constraints.insets = new Insets(0, 0, 10, 12);
    }
}
