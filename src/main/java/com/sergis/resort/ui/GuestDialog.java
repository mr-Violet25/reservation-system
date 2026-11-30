package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.Guest;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;

/** Add or edit a guest. Returns the saved guest, or null when cancelled. */
public final class GuestDialog extends JDialog {

    private final Services services;
    private final User actor;
    private final Guest existing;
    private final JTextField nameField = new JTextField(24);
    private final JTextField phoneField = new JTextField(24);
    private final JTextField emailField = new JTextField(24);
    private final JTextArea notesArea = new JTextArea(3, 24);
    private final JButton saveButton = new JButton("Save");
    private Guest result;

    private GuestDialog(Window owner, Services services, User actor, Guest existing) {
        super(owner, existing == null ? "New guest" : "Edit guest", ModalityType.APPLICATION_MODAL);
        this.services = services;
        this.actor = actor;
        this.existing = existing;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(16, 20, 8, 20));
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.anchor = GridBagConstraints.WEST;
        constraints.insets = new Insets(0, 0, 8, 10);
        constraints.gridx = 0;
        constraints.gridy = 0;

        addRow(form, constraints, 0, "Full name *", nameField);
        addRow(form, constraints, 1, "Phone", phoneField);
        addRow(form, constraints, 2, "Email", emailField);

        constraints.gridy = 3;
        constraints.gridx = 0;
        form.add(new JLabel("Notes"), constraints);
        constraints.gridx = 1;
        constraints.insets = new Insets(0, 0, 8, 0);
        notesArea.setLineWrap(true);
        notesArea.setWrapStyleWord(true);
        form.add(new JScrollPane(notesArea), constraints);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.setOpaque(false);
        JButton cancelButton = new JButton("Cancel");
        cancelButton.addActionListener(e -> dispose());
        saveButton.addActionListener(e -> save());
        buttons.add(cancelButton);
        buttons.add(saveButton);

        JLabel hint = new JLabel("Fields marked * are required.");
        hint.setFont(hint.getFont().deriveFont(Font.PLAIN, hint.getFont().getSize2D() - 1f));

        form.setOpaque(false);
        getContentPane().setBackground(Theme.SURFACE);
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(Ui.dialogHeader(existing == null ? "New guest" : "Edit guest",
                "Contact details and notes for this guest"), BorderLayout.NORTH);
        top.add(form, BorderLayout.CENTER);

        setLayout(new BorderLayout());
        add(top, BorderLayout.CENTER);
        JPanel south = new JPanel(new BorderLayout());
        south.setOpaque(false);
        south.setBorder(BorderFactory.createEmptyBorder(0, 20, 12, 20));
        south.add(hint, BorderLayout.WEST);
        south.add(buttons, BorderLayout.EAST);
        add(south, BorderLayout.SOUTH);

        if (existing != null) {
            nameField.setText(existing.fullName());
            phoneField.setText(existing.phone() == null ? "" : existing.phone());
            emailField.setText(existing.email() == null ? "" : existing.email());
            notesArea.setText(existing.notes() == null ? "" : existing.notes());
        }

        getRootPane().setDefaultButton(saveButton);
        setMinimumSize(new Dimension(430, 280));
        pack();
        setLocationRelativeTo(owner);
        Ui.installEscape(this);
    }

    public static Guest show(Component parent, Services services, User actor, Guest existing) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        GuestDialog dialog = new GuestDialog(owner, services, actor, existing);
        dialog.setVisible(true);
        return dialog.result;
    }

    private void save() {
        String name = nameField.getText().trim();
        if (name.isEmpty()) {
            Ui.info(this, "The guest's name is required.");
            return;
        }
        String phone = phoneField.getText().trim();
        String email = emailField.getText().trim();
        String notes = notesArea.getText().trim();

        Async.run(saveButton, () -> {
            if (existing == null) {
                return services.guests().create(actor, name, phone, email, notes);
            }
            services.guests().update(actor, existing.id(), name, phone, email, notes);
            return new Guest(existing.id(), name, phone.isEmpty() ? null : phone,
                    email.isEmpty() ? null : email, notes.isEmpty() ? null : notes,
                    existing.createdAt());
        }, guest -> {
            result = guest;
            dispose();
        });
    }

    private static void addRow(JPanel form, GridBagConstraints constraints, int row,
                               String label, Component field) {
        constraints.gridy = row;
        constraints.gridx = 0;
        form.add(new JLabel(label), constraints);
        constraints.gridx = 1;
        constraints.insets = new Insets(0, 0, 8, 0);
        form.add(field, constraints);
        constraints.insets = new Insets(0, 0, 8, 10);
    }
}
