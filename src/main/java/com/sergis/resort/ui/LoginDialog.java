package com.sergis.resort.ui;

import com.sergis.resort.model.User;
import com.sergis.resort.service.AuthService;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.KeyEvent;

/** Sign-in window. Closes with a null result when the user cancels. */
public final class LoginDialog extends JDialog {

    private final AuthService auth;
    private final JTextField usernameField = new JTextField(18);
    private final JPasswordField passwordField = new JPasswordField(18);
    private final JButton signInButton = new JButton("Sign in");
    private User result;

    private LoginDialog(Window owner, AuthService auth) {
        super(owner, "Sign in", ModalityType.APPLICATION_MODAL);
        this.auth = auth;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setIconImage(Brand.appIcon());

        getContentPane().setBackground(Theme.SURFACE);
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        form.setBorder(BorderFactory.createEmptyBorder(20, 24, 12, 24));
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = 0;
        constraints.gridy = 0;
        constraints.gridwidth = 2;
        constraints.anchor = GridBagConstraints.WEST;
        constraints.insets = new Insets(0, 0, 14, 0);

        JPanel brand = new JPanel();
        brand.setLayout(new javax.swing.BoxLayout(brand, javax.swing.BoxLayout.Y_AXIS));
        brand.setOpaque(false);
        JLabel logo = new JLabel(Brand.logo(150));
        logo.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel tagline = new JLabel("Reservation system");
        tagline.setFont(Theme.font(Font.PLAIN, 12));
        tagline.setForeground(Theme.MUTED);
        tagline.setAlignmentX(Component.CENTER_ALIGNMENT);
        brand.add(logo);
        brand.add(javax.swing.Box.createVerticalStrut(6));
        brand.add(tagline);
        brand.add(javax.swing.Box.createVerticalStrut(12));
        constraints.fill = GridBagConstraints.HORIZONTAL;
        form.add(brand, constraints);
        constraints.fill = GridBagConstraints.NONE;

        addRow(form, constraints, 1, "Username", usernameField);

        JButton showPassword = new JButton("Show");
        showPassword.setFocusable(false);
        showPassword.addActionListener(e -> {
            if (passwordField.getEchoChar() == (char) 0) {
                passwordField.setEchoChar('•');
                showPassword.setText("Show");
            } else {
                passwordField.setEchoChar((char) 0);
                showPassword.setText("Hide");
            }
        });
        JPanel passwordRow = new JPanel(new BorderLayout(6, 0));
        passwordRow.add(passwordField, BorderLayout.CENTER);
        passwordRow.add(showPassword, BorderLayout.EAST);
        addRow(form, constraints, 2, "Password", passwordRow);

        JPanel buttons = new JPanel();
        buttons.setOpaque(false);
        JButton cancelButton = new JButton("Cancel");
        cancelButton.addActionListener(e -> dispose());
        signInButton.addActionListener(e -> signIn());
        buttons.add(cancelButton);
        buttons.add(signInButton);

        setLayout(new BorderLayout());
        add(form, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(signInButton);
        getRootPane().registerKeyboardAction(e -> dispose(),
                javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);

        setResizable(false);
        pack();
        setLocationRelativeTo(owner);
    }

    /** Shows the dialog and returns the signed-in user, or null when cancelled. */
    public static User show(Component parent, AuthService auth) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        LoginDialog dialog = new LoginDialog(owner, auth);
        dialog.setVisible(true);
        return dialog.result;
    }

    private void signIn() {
        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword());
        if (username.isEmpty() || password.isEmpty()) {
            Ui.info(this, "Enter your username and password.");
            return;
        }
        Async.run(signInButton, () -> auth.login(username, password), user -> {
            result = user;
            dispose();
        });
    }

    private static void addRow(JPanel form, GridBagConstraints constraints, int row,
                               String label, Component field) {
        constraints.gridwidth = 1;
        constraints.gridy = row;
        constraints.gridx = 0;
        constraints.insets = new Insets(0, 0, 10, 12);
        form.add(new JLabel(label), constraints);

        constraints.gridx = 1;
        constraints.insets = new Insets(0, 0, 10, 0);
        field.setPreferredSize(new Dimension(230, field.getPreferredSize().height));
        form.add(field, constraints);
    }
}
