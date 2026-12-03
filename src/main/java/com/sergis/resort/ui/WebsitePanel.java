package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.GalleryItem;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.text.JTextComponent;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The website editor. Writes the same MySQL rows the public portal reads, so changes made
 * here appear on the site without a deploy.
 */
public final class WebsitePanel extends JPanel implements Refreshable {

    private final Services services;
    private final User actor;

    private final Map<String, JTextComponent> contentFields = new LinkedHashMap<>();
    private final GalleryTableModel galleryModel = new GalleryTableModel();
    private final JTable galleryTable = new JTable(galleryModel);
    private final JLabel statusLabel = Ui.pageSubtitle("Loading website content…");

    public WebsitePanel(Services services, User actor) {
        this.services = services;
        this.actor = actor;

        setLayout(new BorderLayout(0, 14));
        setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(Theme.font(Font.PLAIN, 13));
        tabs.addTab("Page content", buildContentTab());
        tabs.addTab("Photo gallery", buildGalleryTab());

        JPanel text = new JPanel();
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.setOpaque(false);
        text.add(Ui.pageTitle("Website content"));
        text.add(Box.createVerticalStrut(3));
        text.add(statusLabel);

        JButton openSite = new JButton("Open website");
        openSite.addActionListener(e -> openWebsite());
        JButton refresh = new JButton("Refresh");
        refresh.addActionListener(e -> loadAll());

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(refresh);
        actions.add(openSite);

        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setOpaque(false);
        header.add(text, BorderLayout.WEST);
        header.add(actions, BorderLayout.EAST);

        add(header, BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);

        setPreferredSize(new Dimension(900, 560));
        loadAll();
    }

    @Override
    public void onShown() {
        loadAll();
    }

    // --- Page content -----------------------------------------------------------

    private JPanel buildContentTab() {
        JPanel form = new FillPanel(new GridBagLayout());
        form.setBackground(Theme.SURFACE);
        form.setBorder(BorderFactory.createEmptyBorder(18, 22, 12, 22));

        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.NORTHWEST;
        c.insets = new Insets(0, 0, 12, 12);
        c.gridx = 0;
        c.gridy = 0;

        addField(form, c, 0, "Hero title", "hero_title", textField(), 38);
        addField(form, c, 1, "Hero introduction", "hero_lead", textArea(3), 38);
        addField(form, c, 2, "About heading", "about_title", textField(), 38);
        addField(form, c, 3, "About introduction", "about_lead", textArea(3), 38);
        addField(form, c, 4, "About paragraph", "about_body", textArea(4), 38);
        addField(form, c, 5, "Address", "contact_address", textArea(2), 38);
        addField(form, c, 6, "Primary phone", "phone_primary", textField(), 24);
        addField(form, c, 7, "Secondary phone", "phone_secondary", textField(), 24);
        addField(form, c, 8, "Email", "email", textField(), 24);
        addField(form, c, 9, "Facebook handle", "facebook_handle", textField(), 24);
        addField(form, c, 10, "Facebook link", "facebook_url", textField(), 38);

        JLabel hint = new JLabel("<html>Wrap words in *asterisks* to italicise them, "
                + "for example the resort name in a heading.</html>");
        hint.setFont(Theme.font(Font.PLAIN, 11));
        hint.setForeground(Theme.MUTED);
        c.gridy = 11;
        c.gridx = 1;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        form.add(hint, c);

        JScrollPane scroll = new JScrollPane(form);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getViewport().setBackground(Theme.SURFACE);
        scroll.getVerticalScrollBar().setUnitIncrement(18);

        JButton reload = new JButton("Discard changes");
        reload.addActionListener(e -> loadAll());
        JButton save = Ui.primary("Save page content");
        save.addActionListener(e -> saveContent(save));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setOpaque(true);
        buttons.setBackground(Theme.CANVAS);
        buttons.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        buttons.add(reload);
        buttons.add(save);

        JPanel tab = new JPanel(new BorderLayout(0, 12));
        tab.setOpaque(false);
        tab.setBorder(BorderFactory.createEmptyBorder(12, 0, 0, 0));
        tab.add(scroll, BorderLayout.CENTER);
        tab.add(buttons, BorderLayout.SOUTH);
        return tab;
    }

    private void addField(JPanel form, GridBagConstraints c, int row, String label,
                          String key, JTextComponent field, int columns) {
        JScrollPane wrapper = field instanceof JTextArea ? new JScrollPane(field) : null;
        if (wrapper != null) {
            wrapper.setPreferredSize(new Dimension(columns * 9, 74));
            wrapper.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
            wrapper.getViewport().setBackground(Theme.SURFACE);
        } else {
            field.setPreferredSize(new Dimension(columns * 9, 32));
            field.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        }
        contentFields.put(key, field);

        c.gridy = row;
        c.gridx = 0;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        JLabel caption = new JLabel(label);
        caption.setFont(Theme.font(Font.PLAIN, 12));
        caption.setForeground(Theme.MUTED);
        form.add(caption, c);
        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(0, 0, 12, 0);
        form.add(wrapper != null ? wrapper : field, c);
        c.insets = new Insets(0, 0, 12, 12);
    }

    /** Lets the form fill the scroller, so fields use the space instead of a narrow column. */
    private static final class FillPanel extends JPanel implements javax.swing.Scrollable {
        FillPanel(java.awt.LayoutManager layout) {
            super(layout);
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 18;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 140;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    private static JTextField textField() {
        JTextField field = new JTextField();
        field.setFont(Theme.font(Font.PLAIN, 13));
        return field;
    }

    private static JTextArea textArea(int rows) {
        JTextArea area = new JTextArea(rows, 30);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(Theme.font(Font.PLAIN, 13));
        area.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        return area;
    }

    private void saveContent(JButton save) {
        Map<String, String> values = new LinkedHashMap<>();
        contentFields.forEach((key, field) -> values.put(key, field.getText()));
        Async.run(save, () -> {
            services.website().saveContent(actor, values);
            return null;
        }, ignored -> {
            statusLabel.setText("Page content saved. The public site shows it on the next load.");
            Ui.info(this, "Website content saved.");
        });
    }

    // --- Gallery ----------------------------------------------------------------

    private JPanel buildGalleryTab() {
        Ui.styleTable(galleryTable);
        galleryTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        galleryTable.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        int[] widths = {220, 150, 70, 110, 90};
        for (int column = 0; column < widths.length; column++) {
            galleryTable.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }
        galleryTable.getColumnModel().getColumn(0).setCellRenderer(Ui.paddedTextRenderer());
        galleryTable.getColumnModel().getColumn(1).setCellRenderer(Ui.paddedTextRenderer());

        JButton add = Ui.primary("Add photo");
        JButton edit = new JButton("Edit");
        JButton delete = new JButton("Delete");
        JButton refresh = new JButton("Refresh");
        edit.setEnabled(false);
        delete.setEnabled(false);

        add.addActionListener(e -> addGallery());
        edit.addActionListener(e -> editGallery());
        delete.addActionListener(e -> deleteGallery());
        refresh.addActionListener(e -> loadAll());
        galleryTable.getSelectionModel().addListSelectionListener(e -> {
            boolean selected = galleryTable.getSelectedRow() >= 0;
            edit.setEnabled(selected);
            delete.setEnabled(selected);
        });
        galleryTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && galleryTable.getSelectedRow() >= 0) {
                    editGallery();
                }
            }
        });

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setOpaque(false);
        buttons.add(delete);
        buttons.add(edit);
        buttons.add(refresh);
        buttons.add(add);

        JPanel tab = new JPanel(new BorderLayout(0, 12));
        tab.setOpaque(false);
        tab.setBorder(BorderFactory.createEmptyBorder(12, 0, 0, 0));
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        JLabel note = Ui.pageSubtitle("Tiles without a photo render as placeholders on the site.");
        top.add(note, BorderLayout.WEST);
        top.add(buttons, BorderLayout.EAST);
        tab.add(top, BorderLayout.NORTH);
        tab.add(Ui.card(Ui.tableScroll(galleryTable)), BorderLayout.CENTER);
        return tab;
    }

    private void addGallery() {
        if (GalleryDialog.show(this, services, actor, null)) {
            loadAll();
        }
    }

    private void editGallery() {
        GalleryItem item = selectedGalleryItem();
        if (item == null) {
            return;
        }
        if (GalleryDialog.show(this, services, actor, item)) {
            loadAll();
        }
    }

    private void deleteGallery() {
        GalleryItem item = selectedGalleryItem();
        if (item == null) {
            return;
        }
        if (!Ui.confirm(this, "Delete the gallery photo \"" + item.title() + "\"?", "Delete photo")) {
            return;
        }
        Async.run(galleryTable, () -> {
            services.website().deleteGallery(actor, item.id(), item.title());
            return null;
        }, ignored -> loadAll());
    }

    private GalleryItem selectedGalleryItem() {
        int viewRow = galleryTable.getSelectedRow();
        return viewRow < 0 ? null
                : galleryModel.get(galleryTable.convertRowIndexToModel(viewRow));
    }

    // --- Loading ----------------------------------------------------------------

    private void loadAll() {
        Async.run(this, () -> new Snapshot(services.website().content(actor),
                        services.website().gallery(actor)),
                snapshot -> {
                    snapshot.content().forEach((key, value) -> {
                        JTextComponent field = contentFields.get(key);
                        if (field != null) {
                            field.setText(value == null ? "" : value);
                        }
                    });
                    galleryModel.setRows(snapshot.gallery());
                    long hidden = snapshot.gallery().stream().filter(item -> !item.active()).count();
                    statusLabel.setText(snapshot.gallery().size() + " gallery tile"
                            + (snapshot.gallery().size() == 1 ? "" : "s")
                            + "  ·  " + hidden + " hidden"
                            + "  ·  changes go live on the next page load");
                },
                this::showLoadError);
    }

    private void showLoadError(Throwable error) {
        if (isMissingCmsTables(error)) {
            statusLabel.setText("Website tables are not installed. Run sql/V1__schema.sql once, then Refresh.");
            return;
        }
        Ui.showError(this, error);
    }

    private static boolean isMissingCmsTables(Throwable error) {
        Throwable current = error;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && (message.contains("site_content")
                    || message.contains("site_gallery")
                    || message.contains("room_site_content"))) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private void openWebsite() {
        String url = System.getProperty("site.url", "http://localhost:3000");
        try {
            if (java.awt.Desktop.isDesktopSupported()) {
                java.awt.Desktop.getDesktop().browse(URI.create(url));
                return;
            }
        } catch (Exception ignored) {
            // Fall through to the message below.
        }
        Ui.info(this, "Open " + url + " in your browser to view the site.");
    }

    private record Snapshot(Map<String, String> content, List<GalleryItem> gallery) {
    }
}
