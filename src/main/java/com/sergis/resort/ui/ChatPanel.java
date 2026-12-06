package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.ChatConversation;
import com.sergis.resort.model.ChatMessage;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * Real-time chat panel: shows conversations waiting for a staff reply. Selecting a
 * conversation opens a modal dialog with its message history and reply box, keeping
 * messages separate from the conversation list.
 */
public final class ChatPanel extends JPanel implements Refreshable {

    private final Services services;
    private final User actor;

    private final ConversationTableModel conversationModel = new ConversationTableModel();
    private final JTable conversationTable = new JTable(conversationModel);

    private final JLabel waitingLabel = Ui.pageSubtitle("0 conversations waiting");
    private final JLabel resultLabel = Ui.pageSubtitle("Loading…");

    private final JButton refreshButton = new JButton("Refresh");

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
        add(Ui.tableScroll(conversationTable), BorderLayout.CENTER);

        refreshButton.addActionListener(e -> refresh());

        conversationTable.getSelectionModel().addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) {
                return;
            }
            Integer conversationId = selectedConversationId();
            if (conversationId == null) {
                return;
            }
            openMessagesDialog(conversationId);
            // Clear selection so the same conversation can be reopened later.
            SwingUtilities.invokeLater(() -> conversationTable.clearSelection());
        });

        setPreferredSize(new Dimension(1000, 560));
        refresh();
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
        });
    }

    private void openMessagesDialog(int conversationId) {
        java.awt.Window parent = SwingUtilities.getWindowAncestor(this);
        JDialog dialog = new JDialog(parent, "Messages", JDialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        Ui.installEscape(dialog);

        JPanel messageListPanel = new JPanel();
        messageListPanel.setLayout(new BoxLayout(messageListPanel, BoxLayout.Y_AXIS));
        messageListPanel.setOpaque(false);
        messageListPanel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JScrollPane messageScroll = new JScrollPane(messageListPanel);
        messageScroll.setBorder(BorderFactory.createEmptyBorder());
        messageScroll.getViewport().setBackground(Theme.SURFACE);
        messageScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);

        JTextField replyField = new JTextField();
        replyField.putClientProperty("JTextField.placeholderText", "Type your reply and press Send…");
        JButton replyButton = new JButton("Send reply");
        Ui.primary(replyButton);

        JPanel input = new JPanel(new BorderLayout(8, 0));
        input.setOpaque(false);
        input.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        input.add(replyField, BorderLayout.CENTER);
        input.add(replyButton, BorderLayout.EAST);

        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.setOpaque(false);
        content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        content.add(Ui.sectionLabel("Messages"), BorderLayout.NORTH);
        content.add(messageScroll, BorderLayout.CENTER);
        content.add(input, BorderLayout.SOUTH);

        dialog.getContentPane().add(content);
        dialog.setSize(520, 600);
        dialog.setLocationRelativeTo(this);

        Runnable loadMessages = () -> Async.run(dialog, () -> services.chat().conversationMessages(actor, conversationId),
                messages -> {
                    messageListPanel.removeAll();
                    int maxBubble = maxBubbleWidth(messageScroll);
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
                    SwingUtilities.invokeLater(() -> {
                        javax.swing.JScrollBar bar = messageScroll.getVerticalScrollBar();
                        bar.setValue(bar.getMaximum());
                    });
                });

        replyButton.addActionListener(e -> {
            String message = replyField.getText();
            String senderName = actor.fullName();
            Async.run(dialog, () -> {
                services.chat().staffReply(actor, conversationId, senderName, message);
                return null;
            }, ignored -> {
                replyField.setText("");
                loadMessages.run();
            });
        });
        replyField.addActionListener(e -> replyButton.doClick());

        loadMessages.run();
        dialog.setVisible(true);
    }

    private int maxBubbleWidth(JScrollPane scroll) {
        int viewportWidth = scroll.getViewport().getWidth();
        if (viewportWidth <= 0) {
            viewportWidth = 420;
        }
        return Math.max(220, Math.min(460, viewportWidth * 2 / 3));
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
