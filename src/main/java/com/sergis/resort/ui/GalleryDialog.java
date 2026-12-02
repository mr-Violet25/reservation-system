package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.GalleryItem;
import com.sergis.resort.model.User;
import com.sergis.resort.service.WebsiteService;

import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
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
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.Window;
import java.io.File;

/** Add or edit one gallery tile, including its photo. */
public final class GalleryDialog extends JDialog {

    private final Services services;
    private final User actor;
    private final GalleryItem existing;

    private final JTextField titleField = new JTextField(24);
    private final JComboBox<String> categoryBox =
            new JComboBox<>(WebsiteService.GALLERY_CATEGORIES.toArray(new String[0]));
    private final JTextArea captionArea = new JTextArea(3, 24);
    private final JSpinner sortSpinner = new JSpinner(new SpinnerNumberModel(10, 0, 999, 10));
    private final JCheckBox activeBox = new JCheckBox("Show on the website", true);
    private final JTextField imageField = new JTextField(18);
    private final JLabel previewLabel = new JLabel("No photo", SwingConstants.CENTER);
    private final JButton saveButton = new JButton("Save");
    private boolean saved;

    private GalleryDialog(Window owner, Services services, User actor, GalleryItem existing) {
        super(owner, existing == null ? "New gallery photo" : "Edit gallery photo",
                ModalityType.APPLICATION_MODAL);
        this.services = services;
        this.actor = actor;
        this.existing = existing;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        imageField.setEditable(false);
        captionArea.setLineWrap(true);
        captionArea.setWrapStyleWord(true);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.NORTHWEST;
        c.insets = new Insets(0, 0, 10, 10);
        c.gridx = 0;
        c.gridy = 0;

        addRow(form, c, 0, "Title *", titleField);
        addRow(form, c, 1, "Category *", categoryBox);
        addRow(form, c, 2, "Caption", new JScrollPane(captionArea));
        addRow(form, c, 3, "Sort order", sortSpinner);
        addRow(form, c, 4, "", activeBox);

        JPanel photo = new JPanel(new BorderLayout(8, 6));
        photo.setOpaque(false);
        JPanel photoButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        photoButtons.setOpaque(false);
        JButton chooseButton = new JButton("Choose photo…");
        chooseButton.addActionListener(e -> choosePhoto(chooseButton));
        JButton removeButton = new JButton("Remove");
        removeButton.addActionListener(e -> {
            imageField.setText("");
            showPreview(null);
        });
        photoButtons.add(chooseButton);
        photoButtons.add(removeButton);
        photo.add(imageField, BorderLayout.NORTH);
        photo.add(photoButtons, BorderLayout.CENTER);

        previewLabel.setPreferredSize(new Dimension(210, 120));
        previewLabel.setOpaque(true);
        previewLabel.setBackground(Theme.HEADER_TINT);
        previewLabel.setBorder(BorderFactory.createLineBorder(Theme.BORDER));

        c.gridy = 5;
        c.gridx = 0;
        form.add(new JLabel("Photo"), c);
        c.gridx = 1;
        JPanel photoColumn = new JPanel(new BorderLayout(0, 8));
        photoColumn.setOpaque(false);
        photoColumn.add(previewLabel, BorderLayout.NORTH);
        photoColumn.add(photo, BorderLayout.CENTER);
        form.add(photoColumn, c);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.setOpaque(false);
        JButton cancelButton = new JButton("Cancel");
        cancelButton.addActionListener(e -> dispose());
        saveButton.addActionListener(e -> save());
        buttons.add(cancelButton);
        buttons.add(saveButton);

        JPanel body = new JPanel(new BorderLayout());
        body.setOpaque(false);
        body.add(form, BorderLayout.CENTER);

        JPanel south = new JPanel(new BorderLayout());
        south.setOpaque(false);
        south.setBorder(BorderFactory.createEmptyBorder(0, 20, 12, 20));
        JLabel hint = new JLabel("<html>Photos are copied into the portal's uploads folder.</html>");
        hint.setFont(Theme.font(java.awt.Font.PLAIN, 11));
        hint.setForeground(Theme.MUTED);
        south.add(hint, BorderLayout.WEST);
        south.add(buttons, BorderLayout.EAST);

        getContentPane().setBackground(Theme.SURFACE);
        setLayout(new BorderLayout());
        add(Ui.dialogHeader(existing == null ? "New gallery photo" : "Edit gallery photo",
                "One tile in the public photo gallery"), BorderLayout.NORTH);
        body.setBorder(BorderFactory.createEmptyBorder(0, 20, 0, 20));
        add(body, BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);

        if (existing != null) {
            titleField.setText(existing.title());
            categoryBox.setSelectedItem(existing.category());
            captionArea.setText(existing.caption() == null ? "" : existing.caption());
            sortSpinner.setValue(existing.sortOrder());
            activeBox.setSelected(existing.active());
            imageField.setText(existing.imagePath() == null ? "" : existing.imagePath());
            showPreview(services.website().resolveImage(existing.imagePath()));
        }

        getRootPane().setDefaultButton(saveButton);
        pack();
        setMinimumSize(new Dimension(560, getHeight()));
        setLocationRelativeTo(owner);
        Ui.installEscape(this);
    }

    public static boolean show(Component parent, Services services, User actor, GalleryItem existing) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        GalleryDialog dialog = new GalleryDialog(owner, services, actor, existing);
        dialog.setVisible(true);
        return dialog.saved;
    }

    private void choosePhoto(Component busy) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Choose a photo");
        chooser.setFileFilter(new FileNameExtensionFilter(
                "Images (JPG, PNG, WEBP, GIF)", "jpg", "jpeg", "png", "webp", "gif"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File file = chooser.getSelectedFile();
        Async.run(busy, () -> services.website().uploadImage(actor, file, "gallery"), path -> {
            imageField.setText(path);
            showPreview(file);
        });
    }

    private void showPreview(File file) {
        if (file == null || !file.isFile()) {
            previewLabel.setIcon(null);
            previewLabel.setText("No photo — the site will show a placeholder");
            return;
        }
        ImageIcon icon = new ImageIcon(file.getAbsolutePath());
        Image scaled = icon.getImage().getScaledInstance(208, 116, Image.SCALE_SMOOTH);
        previewLabel.setIcon(new ImageIcon(scaled));
        previewLabel.setText("");
    }

    private void save() {
        if (titleField.getText().trim().isEmpty()) {
            Ui.info(this, "Give the photo a title.");
            return;
        }
        String imagePath = imageField.getText().trim();
        Async.run(saveButton, () -> services.website().saveGallery(actor,
                        existing == null ? null : existing.id(),
                        titleField.getText(),
                        captionArea.getText(),
                        (String) categoryBox.getSelectedItem(),
                        imagePath.isEmpty() ? null : imagePath,
                        (Integer) sortSpinner.getValue(),
                        activeBox.isSelected()),
                ignored -> {
                    saved = true;
                    dispose();
                });
    }

    private static void addRow(JPanel form, GridBagConstraints c, int row,
                               String label, Component field) {
        c.gridy = row;
        c.gridx = 0;
        form.add(new JLabel(label), c);
        c.gridx = 1;
        c.insets = new Insets(0, 0, 10, 0);
        form.add(field, c);
        c.insets = new Insets(0, 0, 10, 10);
    }
}
