package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.Permission;
import com.sergis.resort.model.Room;
import com.sergis.resort.model.RoomSiteContent;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.Window;
import java.io.File;
import java.math.BigDecimal;

/**
 * Add or edit a room. The lower half edits the website listing (tagline, beds, photo), so a
 * manager changes the public page from the same place the room is priced.
 */
public final class RoomDialog extends JDialog {

    private final Services services;
    private final User actor;
    private final Room existing;
    private final boolean canManageWebsite;

    private final JTextField nameField = new JTextField(22);
    private final JTextField typeField = new JTextField(22);
    private final JSpinner capacitySpinner = new JSpinner(new SpinnerNumberModel(2, 1, 50, 1));
    private final JTextField rateField = new JTextField(12);

    private final JTextField tagField = new JTextField(22);
    private final JTextField bedsField = new JTextField(22);
    private final JTextArea highlightsArea = new JTextArea(2, 22);
    private final JTextField amenitiesField = new JTextField(22);
    private final JSpinner sortSpinner = new JSpinner(new SpinnerNumberModel(10, 0, 999, 10));
    private final JTextField imageField = new JTextField(16);
    private final JLabel previewLabel = new JLabel("No photo", SwingConstants.CENTER);
    private final JLabel photoHint = new JLabel(" ");
    private File pendingImage;

    private final JButton saveButton = new JButton("Save");
    private Room result;

    private RoomDialog(Window owner, Services services, User actor, Room existing) {
        super(owner, existing == null ? "New room" : "Edit room", ModalityType.APPLICATION_MODAL);
        this.services = services;
        this.actor = actor;
        this.existing = existing;
        this.canManageWebsite = actor.role().has(Permission.MANAGE_WEBSITE);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(Theme.SURFACE);
        form.setBorder(BorderFactory.createEmptyBorder(16, 20, 8, 20));
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 10, 10);
        c.gridx = 0;
        c.gridy = 0;

        addRow(form, c, 0, "Name *", nameField);
        addRow(form, c, 1, "Type *", typeField);
        addRow(form, c, 2, "Capacity *", capacitySpinner);
        addRow(form, c, 3, "Rate per night *", rateField);

        int nextRow = 4;
        if (canManageWebsite) {
            nextRow = addWebsiteSection(form, c, nextRow);
        }

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.setOpaque(false);
        JButton cancelButton = new JButton("Cancel");
        cancelButton.addActionListener(e -> dispose());
        saveButton.addActionListener(e -> save());
        buttons.add(cancelButton);
        buttons.add(saveButton);

        JLabel hint = new JLabel("<html>Rate changes apply to new bookings only.<br>"
                + "Existing reservations keep the price they were booked at.</html>");
        hint.setFont(Theme.font(Font.PLAIN, 11));
        hint.setForeground(Theme.MUTED);

        JPanel south = new JPanel(new BorderLayout());
        south.setOpaque(false);
        south.setBorder(BorderFactory.createEmptyBorder(8, 20, 12, 20));
        south.add(hint, BorderLayout.WEST);
        south.add(buttons, BorderLayout.EAST);

        JScrollPane scroll = new JScrollPane(form);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(Theme.SURFACE);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setPreferredSize(new Dimension(600, canManageWebsite ? 500 : 180));

        getContentPane().setBackground(Theme.SURFACE);
        setLayout(new BorderLayout());
        add(Ui.dialogHeader(existing == null ? "New room" : "Edit room",
                "Rooms, cottages and the website listing guests see"), BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);

        if (existing != null) {
            nameField.setText(existing.name());
            typeField.setText(existing.type());
            capacitySpinner.setValue(existing.capacity());
            rateField.setText(existing.ratePerNight().toPlainString());
            if (canManageWebsite) {
                loadWebsiteContent(existing.id());
            }
        } else {
            rateField.setText("2500.00");
        }

        getRootPane().setDefaultButton(saveButton);
        setMinimumSize(new Dimension(canManageWebsite ? 580 : 470, canManageWebsite ? 560 : 250));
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

    // --- Website listing --------------------------------------------------------

    private int addWebsiteSection(JPanel form, GridBagConstraints c, int row) {
        c.gridy = row;
        c.gridx = 0;
        c.gridwidth = 2;
        c.insets = new Insets(10, 0, 10, 0);
        form.add(Ui.sectionLabel("Website listing"), c);
        c.gridwidth = 1;
        c.insets = new Insets(0, 0, 10, 10);
        row++;

        highlightsArea.setLineWrap(true);
        highlightsArea.setWrapStyleWord(true);
        highlightsArea.setFont(Theme.font(Font.PLAIN, 13));
        highlightsArea.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        JScrollPane highlightsScroll = new JScrollPane(highlightsArea);
        highlightsScroll.setPreferredSize(new Dimension(320, 64));
        highlightsScroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        highlightsScroll.getViewport().setBackground(Theme.SURFACE);

        addRow(form, c, row++, "Display tag", tagField);
        addRow(form, c, row++, "Beds", bedsField);
        addRow(form, c, row++, "Highlights", highlightsScroll);
        addRow(form, c, row++, "Amenities (comma separated)", amenitiesField);
        addRow(form, c, row++, "Sort order", sortSpinner);
        return addPhotoRow(form, c, row);
    }

    private int addPhotoRow(JPanel form, GridBagConstraints c, int row) {
        imageField.setEditable(false);

        previewLabel.setPreferredSize(new Dimension(200, 110));
        previewLabel.setOpaque(true);
        previewLabel.setBackground(Theme.HEADER_TINT);
        previewLabel.setBorder(BorderFactory.createLineBorder(Theme.BORDER));

        JButton choose = new JButton("Choose photo…");
        choose.addActionListener(e -> choosePhoto(choose));
        JButton remove = new JButton("Remove");
        remove.addActionListener(e -> {
            pendingImage = null;
            imageField.setText("");
            showPreview(null);
            photoHint.setText("No photo — the site will show a placeholder.");
        });

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        buttons.setOpaque(false);
        buttons.add(choose);
        buttons.add(remove);

        JPanel photo = new JPanel(new BorderLayout(0, 6));
        photo.setOpaque(false);
        photo.add(previewLabel, BorderLayout.NORTH);
        photo.add(buttons, BorderLayout.CENTER);
        photo.add(imageField, BorderLayout.SOUTH);

        photoHint.setFont(Theme.font(Font.PLAIN, 11));
        photoHint.setForeground(Theme.MUTED);

        c.gridy = row;
        c.gridx = 0;
        form.add(new JLabel("Photo"), c);
        c.gridx = 1;
        c.insets = new Insets(0, 0, 10, 0);
        JPanel column = new JPanel(new BorderLayout(0, 4));
        column.setOpaque(false);
        column.add(photo, BorderLayout.CENTER);
        column.add(photoHint, BorderLayout.SOUTH);
        form.add(column, c);
        c.insets = new Insets(0, 0, 10, 10);
        return row + 1;
    }

    private void loadWebsiteContent(int roomId) {
        Async.runQuietly(() -> services.website().roomContent(actor, roomId), content -> {
            tagField.setText(nullToEmpty(content.displayTag()));
            bedsField.setText(nullToEmpty(content.beds()));
            highlightsArea.setText(nullToEmpty(content.highlights()));
            amenitiesField.setText(nullToEmpty(content.amenities()));
            sortSpinner.setValue(content.sortOrder());
            imageField.setText(nullToEmpty(content.imagePath()));
            showPreview(services.website().resolveImage(content.imagePath()));
            photoHint.setText(content.imagePath() == null
                    ? "No photo — the site will show a placeholder."
                    : "Current photo: " + content.imagePath());
        }, error -> photoHint.setText("Could not load this room's website listing."));
    }

    private void choosePhoto(Component busy) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Choose a photo");
        chooser.setFileFilter(new FileNameExtensionFilter(
                "Images (JPG, PNG, WEBP, GIF)", "jpg", "jpeg", "png", "webp", "gif"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        pendingImage = chooser.getSelectedFile();
        showPreview(pendingImage);
        photoHint.setText("New photo selected — uploaded when you save the room.");
    }

    private void showPreview(File file) {
        if (file == null || !file.isFile()) {
            previewLabel.setIcon(null);
            previewLabel.setText("No photo");
            imageField.setText("");
            return;
        }
        ImageIcon icon = new ImageIcon(file.getAbsolutePath());
        Image scaled = icon.getImage().getScaledInstance(196, 106, Image.SCALE_SMOOTH);
        previewLabel.setIcon(new ImageIcon(scaled));
        previewLabel.setText("");
    }

    // --- Saving -----------------------------------------------------------------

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
        String tag = trimmed(tagField);
        String beds = trimmed(bedsField);
        String highlights = trimmed(highlightsArea.getText());
        String amenities = trimmed(amenitiesField.getText());
        String imagePath = imageField.getText().trim();
        int sortOrder = (Integer) sortSpinner.getValue();

        Async.run(saveButton, () -> {
            Room saved;
            if (existing == null) {
                saved = services.rooms().create(actor, name, type, capacity, rate);
            } else {
                services.rooms().update(actor, existing.id(), name, type, capacity, rate);
                saved = new Room(existing.id(), name, type, capacity, rate, existing.active());
            }
            if (canManageWebsite) {
                String path = imagePath;
                if (pendingImage != null) {
                    path = services.website().uploadImage(actor, pendingImage, "room-" + saved.id());
                }
                services.website().saveRoomContent(actor, new RoomSiteContent(
                        saved.id(), tag, beds, highlights, amenities,
                        path.isEmpty() ? null : path, sortOrder));
            }
            return saved;
        }, saved -> {
            result = saved;
            dispose();
        });
    }

    // --- Small helpers ----------------------------------------------------------

    private static String trimmed(JTextField field) {
        return field.getText() == null || field.getText().trim().isEmpty()
                ? null : field.getText().trim();
    }

    private static String trimmed(String text) {
        return text == null || text.trim().isEmpty() ? null : text.trim();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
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
