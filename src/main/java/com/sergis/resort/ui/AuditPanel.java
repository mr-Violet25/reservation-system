package com.sergis.resort.ui;

import com.github.lgooddatepicker.components.DatePicker;
import com.github.lgooddatepicker.components.DatePickerSettings;
import com.sergis.resort.Services;
import com.sergis.resort.model.User;
import com.sergis.resort.service.AuditPage;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;

/** Read-only audit trail, newest first, filtered and paged so the whole table is never loaded. */
public final class AuditPanel extends JPanel implements Refreshable {

    private static final int PAGE_SIZE = 50;

    private final Services services;
    private final User actor;

    private final DatePicker fromPicker;
    private final DatePicker toPicker;
    private final JTextField userField = new JTextField(10);
    private final JTextField actionField = new JTextField(12);
    private final AuditTableModel model = new AuditTableModel();
    private final JTable table = new JTable(model);
    private final JLabel pageLabel = new JLabel(" ");
    private final JButton prevButton = new JButton("Previous");
    private final JButton nextButton = new JButton("Next");

    private int pageIndex;
    private int pageCount = 1;

    public AuditPanel(Services services, User actor) {
        this.services = services;
        this.actor = actor;
        setLayout(new BorderLayout(0, 14));
        setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));

        fromPicker = datePicker();
        toPicker = datePicker();

        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        filters.setOpaque(false);
        filters.add(new JLabel("From"));
        filters.add(fromPicker);
        filters.add(new JLabel("To"));
        filters.add(toPicker);
        filters.add(new JLabel("User"));
        Ui.placeholder(userField, "username");
        filters.add(userField);
        filters.add(new JLabel("Action"));
        Ui.placeholder(actionField, "e.g. PAYMENT");
        filters.add(actionField);
        JButton searchButton = new JButton("Search");
        searchButton.addActionListener(e -> {
            pageIndex = 0;
            load();
        });
        JButton clearButton = new JButton("Clear");
        clearButton.addActionListener(e -> {
            fromPicker.setDate(null);
            toPicker.setDate(null);
            userField.setText("");
            actionField.setText("");
            pageIndex = 0;
            load();
        });
        filters.add(searchButton);
        filters.add(clearButton);
        userField.addActionListener(e -> {
            pageIndex = 0;
            load();
        });
        actionField.addActionListener(e -> {
            pageIndex = 0;
            load();
        });

        Ui.styleTable(table);
        table.setRowHeight(26);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
        int[] widths = {170, 130, 210, 150, 420};
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }
        table.getColumnModel().getColumn(4).setCellRenderer(Ui.paddedTextRenderer());

        JPanel pager = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        pager.setOpaque(false);
        prevButton.addActionListener(e -> {
            if (pageIndex > 0) {
                pageIndex--;
                load();
            }
        });
        nextButton.addActionListener(e -> {
            if (pageIndex + 1 < pageCount) {
                pageIndex++;
                load();
            }
        });
        pager.add(prevButton);
        pager.add(nextButton);
        pager.add(pageLabel);

        JPanel headerText = new JPanel();
        headerText.setLayout(new javax.swing.BoxLayout(headerText, javax.swing.BoxLayout.Y_AXIS));
        headerText.setOpaque(false);
        headerText.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);
        headerText.add(Ui.pageTitle("Audit log"));
        headerText.add(javax.swing.Box.createVerticalStrut(3));
        headerText.add(Ui.pageSubtitle("Every change, newest first"));

        JPanel top = new JPanel();
        top.setLayout(new javax.swing.BoxLayout(top, javax.swing.BoxLayout.Y_AXIS));
        top.setOpaque(false);
        top.add(headerText);
        top.add(javax.swing.Box.createVerticalStrut(14));
        JPanel filterCard = Ui.card(filters);
        filterCard.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);
        filterCard.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE,
                filterCard.getPreferredSize().height));
        top.add(filterCard);
        top.add(javax.swing.Box.createVerticalStrut(12));

        add(top, BorderLayout.NORTH);
        add(Ui.card(Ui.tableScroll(table)), BorderLayout.CENTER);
        add(pager, BorderLayout.SOUTH);

        load();
    }

    @Override
    public void onShown() {
        load();
    }

    private void load() {
        int requestedPage = pageIndex;
        Async.runQuietly(() -> services.audit().page(actor, fromPicker.getDate(),
                toPicker.getDate(), userField.getText(), actionField.getText(),
                requestedPage, PAGE_SIZE), result -> render(requestedPage, result),
                error -> {
                });
    }

    private void render(int requestedPage, AuditPage result) {
        if (result.entries().isEmpty() && result.total() > 0 && requestedPage > result.pageCount() - 1) {
            // The filters changed under this page number; jump to the last page that exists.
            pageIndex = result.pageCount() - 1;
            load();
            return;
        }
        pageIndex = requestedPage;
        pageCount = result.pageCount();
        model.setRows(result.entries());
        pageLabel.setText("Page " + (pageIndex + 1) + " of " + pageCount
                + "  ·  " + result.total() + " entries");
        prevButton.setEnabled(pageIndex > 0);
        nextButton.setEnabled(pageIndex + 1 < pageCount);
    }

    private static DatePicker datePicker() {
        DatePickerSettings settings = new DatePickerSettings();
        settings.setAllowEmptyDates(true);
        settings.setFormatForDatesCommonEra("MMM d, yyyy");
        settings.setFormatForDatesBeforeCommonEra("MMM d, yyyy");
        DatePicker picker = new DatePicker(settings);
        picker.setPreferredSize(new Dimension(140, 26));
        return picker;
    }
}
