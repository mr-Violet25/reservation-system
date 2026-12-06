package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.ChatConversation;
import com.sergis.resort.model.ChatMessage;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * Real-time chat panel: shows conversations waiting for a staff reply, lets staff read the
 * message history and send a reply. Replies are written to the same MySQL database the
 * online portal uses, so the guest sees them instantly.
 */
public final class ChatPanel extends JPanel implements Refreshable {

    private final Services services;
    private final User actor;

    private final ConversationTableModel conversationModel = new ConversationTableModel();
    private final JTable conversationTable = new JTable(conversationModel);

    private final JPanel messageListPanel = new JPanel();
    private final JScrollPane messageScroll = new JScrollPane(messageListPanel);

    private final JButton refreshButton = new JButton("Refresh");
    private final JButton replyButton = new JButton("Send reply");
    private final JTextField replyField = new JTextField();
    private final JLabel waitingLabel = Ui.pageSubtitle("0 conversations waiting");
    private final JLabel resultLabel = Ui.pageSubtitle("Loading…");

    private Integer selectedConversationId;

    public ChatPanel(Services services, User actor) {
        this.services = services;
        this.actor = actor;

        setLayout(new BorderLayout(0, 12));
        setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));

        Ui.styleTable(conversationTable);
        conversationTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        conversationTable.getColumnModel().getColumn(0).setPreferredWidth(50);
        conversationTable.getColumnModel().getColumn(1).setPreferredWidth(150);
        conversationTable.getColumnModel().getColumn(2).setPreferredWidth(200);
        conversationTable.getColumnModel().getColumn(3).setPreferredWidth(90);
        conversationTable.getColumnModel().getColumn(4).setPreferredWidth(120);
        // Compress long last-message previews like a messenger chat list (ellipsis + tooltip).
        conversationTable.getColumnModel().getColumn(2).setCellRenderer(new javax.swing.table.DefaultTableCellRenderer() {
            @Override
            public java.awt.Component getTableCellRendererComponent(JTable table, Object value,
                                                                   boolean isSelected, boolean hasFocus,
                                                                   int row, int column) {
                java.awt.Component c = super.getTableCellRendererComponent(table, value, isSelected,
                        hasFocus, row, column);
                String text = value == null ? "" : value.toString().replaceAll("\\s+", " ").trim();
                String preview = text.length() > 48 ? text.substring(0, 48).trim() + "…" : text;
                setText(preview);
                setToolTipText(text.isEmpty() ? null : text);
                return c;
            }
        });

        messageListPanel.setLayout(new BoxLayout(messageListPanel, BoxLayout.Y_AXIS));
        messageListPanel.setOpaque(false);
        messageListPanel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        messageScroll.setBorder(BorderFactory.createEmptyBorder());
        messageScroll.getViewport().setBackground(Theme.SURFACE);
        messageScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);

        JPanel top = new JPanel(new BorderLayout(16, 0));
        top.setOpaque(false);
        JPanel text = new JPanel();
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.setOpaque(false);
        text.add(Ui.pageTitle("Chat"));
        text.add(Box.createVerticalStrut(3));
        text.add(waitingLabel);
        text.add(Box.createVerticalStrut(3));
        text.add(resultLabel);
        top.add(text, BorderLayout.WEST);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(refreshButton);
        top.add(actions, BorderLayout.EAST);

        add(top, BorderLayout.NORTH);

        javax.swing.JSplitPane split = new javax.swing.JSplitPane(
                javax.swing.JSplitPane.HORIZONTAL_SPLIT,
                leftPane(), rightPane());
        split.setResizeWeight(0.45);
        split.setDividerLocation(420);
        split.setBorder(BorderFactory.createEmptyBorder());
        split.setOpaque(false);
        add(split, BorderLayout.CENTER);

        replyField.putClientProperty("JTextField.placeholderText",
                "Type your reply and press Send…");
        replyField.addActionListener(e -> sendReply());
        replyButton.addActionListener(e -> sendReply());
        refreshButton.addActionListener(e -> refresh());

        conversationTable.getSelectionModel().addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) {
                return;
            }
            selectedConversationId = selectedConversationId();
            loadMessages(selectedConversationId);
        });

        setPreferredSize(new Dimension(1000, 560));
        refresh();
    }

    private JPanel leftPane() {
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setOpaque(false);
        panel.add(Ui.sectionLabel("Conversations  ·  waiting first"), BorderLayout.NORTH);
        panel.add(Ui.tableScroll(conversationTable), BorderLayout.CENTER);
        return panel;
    }

    private JPanel rightPane() {
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setOpaque(false);
        panel.add(Ui.sectionLabel("Messages"), BorderLayout.NORTH);
        panel.add(messageScroll, BorderLayout.CENTER);

        JPanel input = new JPanel(new BorderLayout(8, 0));
        input.setOpaque(false);
        input.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        input.add(replyField, BorderLayout.CENTER);
        input.add(replyButton, BorderLayout.EAST);
        panel.add(input, BorderLayout.SOUTH);
        return panel;
    }

    @Override
    public void onShown() {
        refresh();
    }

    public void refresh() {
        Async.run(this, () -> {
            List<ChatConversation> waiting = services.chat().waitingConversations(actor);
            int count = services.chat().waitingCount(actor);
            return new Object[]{waiting, count};
        }, data -> {
            @SuppressWarnings("unchecked")
            List<ChatConversation> waiting = (List<ChatConversation>) data[0];
            int count = (Integer) data[1];
            conversationModel.setRows(waiting);
            waitingLabel.setText(count == 0
                    ? "No conversations waiting"
                    : count + " conversation" + (count == 1 ? "" : "s") + " waiting");
            resultLabel.setText(waiting.isEmpty()
                    ? "No conversations waiting for a reply."
                    : "Select a conversation to read and reply.");
            if (selectedConversationId != null && !waiting.isEmpty()) {
                boolean stillThere = waiting.stream()
                        .anyMatch(c -> c.id() == selectedConversationId);
                if (!stillThere) {
                    selectedConversationId = null;
                    clearMessages();
                } else {
                    // Keep the message pane in sync when new customer messages arrive.
                    loadMessages(selectedConversationId);
                }
            }
        });
    }

    private void loadMessages(Integer conversationId) {
        if (conversationId == null) {
            clearMessages();
            return;
        }
        Async.run(this, () -> services.chat().conversationMessages(actor, conversationId),
                messages -> renderMessages(messages));
    }

    private void renderMessages(List<ChatMessage> messages) {
        messageListPanel.removeAll();
        int maxBubble = maxBubbleWidth();
        for (ChatMessage m : messages) {
            boolean self = "staff".equals(m.senderType());
            String sender = switch (m.senderType()) {
                case "guest" -> m.senderName();
                case "ai" -> m.senderName() + " (AI)";
                default -> m.senderName();
            };
            messageListPanel.add(MessageBubble.create(
                    m.message(), self, self ? null : sender, Ui.dateTime(m.createdAt()), maxBubble));
        }
        messageListPanel.add(Box.createVerticalGlue());
        messageListPanel.revalidate();
        messageListPanel.repaint();
        scrollToBottom();
    }

    private void clearMessages() {
        messageListPanel.removeAll();
        messageListPanel.revalidate();
        messageListPanel.repaint();
    }

    private int maxBubbleWidth() {
        int viewportWidth = messageScroll.getViewport().getWidth();
        if (viewportWidth <= 0) {
            viewportWidth = 420;
        }
        return Math.max(220, Math.min(460, viewportWidth * 2 / 3));
    }

    private void scrollToBottom() {
        SwingUtilities.invokeLater(() -> {
            javax.swing.JScrollBar bar = messageScroll.getVerticalScrollBar();
            bar.setValue(bar.getMaximum());
        });
    }

    private Integer selectedConversationId() {
        int viewRow = conversationTable.getSelectedRow();
        if (viewRow < 0) {
            return null;
        }
        int modelRow = conversationTable.convertRowIndexToModel(viewRow);
        Object value = conversationTable.getModel().getValueAt(modelRow, 0);
        return value instanceof Integer id ? id : null;
    }

    private void sendReply() {
        if (selectedConversationId == null) {
            Ui.info(this, "Select a conversation first.");
            return;
        }
        String message = replyField.getText();
        String senderName = actor.fullName();
        int conversationId = selectedConversationId;
        Async.run(this, () -> {
            services.chat().staffReply(actor, conversationId, senderName, message);
            return null;
        }, ignored -> {
            replyField.setText("");
            refresh();
            loadMessages(conversationId);
        });
    }

    /* ---------------------------------------------------------------- */
    private static final class ConversationTableModel extends AbstractTableModel {
        private static final String[] COLUMNS = {"#", "Guest", "Last message", "Status", "Updated"};
        private List<ChatConversation> rows = new ArrayList<>();

        void setRows(List<ChatConversation> rows) {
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
            return columnIndex == 0 ? Integer.class : String.class;
        }

        @Override
        public Object getValueAt(int rowIndex, int columnIndex) {
            ChatConversation row = rows.get(rowIndex);
            return switch (columnIndex) {
                case 0 -> row.id();
                case 1 -> row.guestName();
                case 2 -> (row.lastMessage() == null ? "" : row.lastMessage());
                case 3 -> statusLabel(row);
                case 4 -> Ui.dateTime(row.updatedAt());
                default -> "";
            };
        }

        private static String statusLabel(ChatConversation row) {
            if ("WAITING_STAFF".equals(row.status()) || row.needsHuman()) {
                return "Waiting";
            }
            String status = row.status() == null ? ""
                    : row.status().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
            return status.isEmpty() ? ""
                    : Character.toUpperCase(status.charAt(0)) + status.substring(1);
        }
    }
}
