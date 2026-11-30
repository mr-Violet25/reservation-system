package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.Room;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.math.BigDecimal;

/** Add or edit a room. Returns the saved room, or null when cancelled. */
public final class RoomDialog extends JDialog {

    private final Services services;
    private final User actor;
    private final Room existing;
    private final JTextField nameField = new JTextField(22);
    private final JTextField typeField = new JTextField(22);
    private final JSpinner capacitySpinner = new JSpinner(new SpinnerNumberModel(2, 1, 50, 1));
    private final JTextField rateField = new JTextField(12);
    private final JButton saveButton = new JButton("Save");
    private Room result;

    private RoomDialog(Window owner, Services services, User actor, Room existing) {
        super(owner, existing == null ? "New room" : "Edit room", ModalityType.APPLICATION_MODAL);
        this.services = services;
        this.actor = actor;
        this.existing = existing;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(16, 20, 8, 20));
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.anchor = GridBagConstraints.WEST;
        constraints.insets = new Insets(0, 0, 10, 10);
        constraints.gridx = 0;
        constraints.gridy = 0;

        addRow(form, constraints, 0, "Name *", nameField);
        addRow(form, constraints, 1, "Type *", typeField);
        addRow(form, constraints, 2, "Capacity *", capacitySpinner);
        addRow(form, constraints, 3, "Rate per night *", rateField);

        JLabel hint = new JLabel("<html>Rate changes apply to new bookings only.<br>"
                + "Existing reservations keep the price they were booked at.</html>");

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
        top.add(Ui.dialogHeader(existing == null ? "New room" : "Edit room",
                "Rooms and cottages guests can book"), BorderLayout.NORTH);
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
            nameField.setText(existing.name());
            typeField.setText(existing.type());
            capacitySpinner.setValue(existing.capacity());
            rateField.setText(existing.ratePerNight().toPlainString());
        } else {
            rateField.setText("2500.00");
        }

        getRootPane().setDefaultButton(saveButton);
        setMinimumSize(new Dimension(470, 250));
        pack();
        setLocationRelativeTo(owner);
        Ui.installEscape(this);
    }

    public static Room show(Component parent, Services services, User actor, Room existing) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        RoomDialog dialog = new RoomDialog(owner, services, actor, existing);
        dialog.setVisible(true);
        return dialog.result;
    }

    private void save() {
        String name = nameField.getText().trim();
        String type = typeField.getText().trim();
        BigDecimal rate;
        try {
            rate = Ui.parseMoney(rateField.getText());
        } catch (NumberFormatException e) {
            Ui.info(this, "Enter the nightly rate as a number, for example 2500.00.");
            return;
        }
        if (name.isEmpty() || type.isEmpty()) {
            Ui.info(this, "Name and type are required.");
            return;
        }
        int capacity = (Integer) capacitySpinner.getValue();

        Async.run(saveButton, () -> {
            if (existing == null) {
                return services.rooms().create(actor, name, type, capacity, rate);
            }
            services.rooms().update(actor, existing.id(), name, type, capacity, rate);
            return new Room(existing.id(), name, type, capacity, rate, existing.active());
        }, saved -> {
            result = saved;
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
        form.add(field, constraints);
        constraints.insets = new Insets(0, 0, 10, 10);
    }
}
