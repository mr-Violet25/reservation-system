package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.StaffChatMessage;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Internal staff chat: Front Desk and Manager message each other. */
public final class StaffChatPanel extends JPanel implements Refreshable {

    private static final Logger LOG = Logger.getLogger(StaffChatPanel.class.getName());

    private final Services services;
    private final User actor;

    private final MessageTableModel messageModel = new MessageTableModel();
    private final JTable messageTable = new JTable(messageModel);

    private final JTextField inputField = new JTextField();
    private final JButton sendButton = new JButton("Send");
    private final JButton refreshButton = new JButton("Refresh");
    private final JLabel statusLabel = Ui.pageSubtitle("Loading…");

    private final Timer poller;

    public StaffChatPanel(Services services, User actor) {
        this.services = services;
        this.actor = actor;

        setLayout(new BorderLayout(0, 12));
        setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));

        Ui.styleTable(messageTable);
        messageTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        messageTable.getColumnModel().getColumn(0).setPreferredWidth(140);
        messageTable.getColumnModel().getColumn(1).setPreferredWidth(120);
        messageTable.getColumnModel().getColumn(2).setPreferredWidth(400);

        JPanel top = new JPanel(new BorderLayout(16, 0));
        top.setOpaque(false);
        JPanel text = new JPanel();
        text.setLayout(new javax.swing.BoxLayout(text, javax.swing.BoxLayout.Y_AXIS));
        text.setOpaque(false);
        text.add(Ui.pageTitle("Staff chat"));
        text.add(javax.swing.Box.createVerticalStrut(3));
        text.add(Ui.pageSubtitle("Front desk and manager messages"));
        text.add(javax.swing.Box.createVerticalStrut(3));
        text.add(statusLabel);
        top.add(text, BorderLayout.WEST);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(refreshButton);
        top.add(actions, BorderLayout.EAST);

        add(top, BorderLayout.NORTH);
        add(Ui.tableScroll(messageTable), BorderLayout.CENTER);

        JPanel input = new JPanel(new BorderLayout(8, 0));
        input.setOpaque(false);
        input.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        inputField.putClientProperty("JTextField.placeholderText", "Type a message to the team…");
        inputField.addActionListener(e -> send());
        sendButton.addActionListener(e -> send());
        refreshButton.addActionListener(e -> refresh());
        input.add(inputField, BorderLayout.CENTER);
        input.add(sendButton, BorderLayout.EAST);
        add(input, BorderLayout.SOUTH);

        setPreferredSize(new Dimension(1000, 560));

        poller = new Timer(30_000, e -> refresh());
        poller.setRepeats(true);
        poller.start();

        refresh();
    }

    @Override
    public void onShown() {
        refresh();
    }

    public void refresh() {
        // Runs every 30 seconds, often while another screen is open, so a failure is
        // reported in the status line instead of a modal dialog over the whole console.
        Async.runQuietly(() -> services.staffChat().messages(actor), rows -> {
            messageModel.setRows(rows);
            statusLabel.setText(rows.isEmpty()
                    ? "No messages yet. Start the conversation."
                    : rows.size() + " message" + (rows.size() == 1 ? "" : "s"));
            scrollToBottom();
        }, error -> {
            LOG.log(Level.WARNING, "Staff chat refresh failed", error);
            statusLabel.setText("Messages could not be loaded. Check the database and press Refresh.");
        });
    }

    private void send() {
        String text = inputField.getText();
        Async.run(this, () -> {
            services.staffChat().send(actor, text);
            return null;
        }, ignored -> {
            inputField.setText("");
            refresh();
        });
    }

    private void scrollToBottom() {
        SwingUtilities.invokeLater(() -> {
            int last = messageTable.getRowCount() - 1;
            if (last >= 0) {
                messageTable.scrollRectToVisible(messageTable.getCellRect(last, 0, true));
            }
        });
    }

    /* ---------------------------------------------------------------- */
    private static final class MessageTableModel extends AbstractTableModel {
        private static final String[] COLUMNS = {"When", "From", "Message"};
        private List<StaffChatMessage> rows = new ArrayList<>();

        void setRows(List<StaffChatMessage> rows) {
            this.rows = new ArrayList<>(rows);
            fireTableDataChanged();
        }

        @Override
        public int getRowCount() {
            return rows.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMNS[column];
        }

        @Override
        public Class<?> getColumnClass(int columnIndex) {
            return String.class;
        }

        @Override
        public Object getValueAt(int rowIndex, int columnIndex) {
            StaffChatMessage row = rows.get(rowIndex);
            String who = row.senderName() + " (" + roleLabel(row.senderRole()) + ")";
            return switch (columnIndex) {
                case 0 -> Ui.dateTime(row.createdAt());
                case 1 -> who;
                case 2 -> row.message();
                default -> "";
            };
        }

        private static String roleLabel(String role) {
            if (role == null) return "";
            return switch (role) {
                case "FRONT_DESK" -> "Front desk";
                case "MANAGER" -> "Manager";
                default -> role;
            };
        }
    }
}