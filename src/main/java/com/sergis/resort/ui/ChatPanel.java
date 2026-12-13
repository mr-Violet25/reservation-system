package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.ChatConversation;
import com.sergis.resort.model.ChatMessage;
import com.sergis.resort.model.StaffChatMessage;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Unified messages panel: guest conversations (front desk inbox) and the internal
 * team chat live in one sidebar, with a shared thread view on the right. Styled
 * like a professional messenger (conversation list + thread + date separators).
 */
public final class ChatPanel extends JPanel implements Refreshable {

    private final Services services;
    private final User actor;

    // ---- sidebar ----
    private final DefaultListModel<ChatConversation> guestModel = new DefaultListModel<>();
    private final JList<ChatConversation> guestList = new JList<>(guestModel);
    private final DefaultListModel<String> teamModel = new DefaultListModel<>();
    private final JList<String> teamList = new JList<>(teamModel);

    // ---- thread ----
    private final JPanel threadPanel = new JPanel();
    private final JScrollPane threadScroll;

    // ---- header / filters ----
    private final JLabel waitingLabel = Ui.pageSubtitle("0 conversations waiting");
    private final JLabel statusLabel = Ui.pageSubtitle("Select a conversation to read and reply.");
    private final JComboBox<String> filterCombo = new JComboBox<>(
            new DefaultComboBoxModel<>(new String[]{"Waiting", "Mine", "All"}));
    private final JTextField searchField = new JTextField();
    private final JButton refreshButton = new JButton("Refresh");
    private final JButton assignButton = new JButton("Assign to me");

    // ---- input ----
    private final JTextArea inputArea = new JTextArea(3, 20);
    private final JButton sendButton = new JButton("Send");

    private ChatConversation selectedGuest;
    private boolean teamSelected;
    private List<ChatConversation> allGuestConversations = new ArrayList<>();
    private List<StaffChatMessage> teamMessages = new ArrayList<>();
    private LocalDateTime teamSeen = LocalDateTime.now();

    private final Timer poller;

    public ChatPanel(Services services, User actor) {
        this.services = services;
        this.actor = actor;

        setLayout(new BorderLayout(0, 12));
        setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));

        threadPanel.setLayout(new BoxLayout(threadPanel, BoxLayout.Y_AXIS));
        threadPanel.setOpaque(false);
        threadPanel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        threadScroll = new JScrollPane(threadPanel);
        threadScroll.setBorder(BorderFactory.createEmptyBorder());
        threadScroll.getViewport().setBackground(Theme.SURFACE);
        threadScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);

        guestList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        guestList.setCellRenderer(new GuestRenderer());
        guestList.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) {
                return;
            }
            if (guestList.getSelectedValue() != null) {
                teamList.clearSelection();
                teamSelected = false;
                selectedGuest = guestList.getSelectedValue();
                loadGuestThread(selectedGuest);
            }
        });

        teamModel.addElement("Team chat");
        teamList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        teamList.setCellRenderer(new TeamRenderer());
        teamList.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) {
                return;
            }
            if (teamList.getSelectedValue() != null) {
                guestList.clearSelection();
                selectedGuest = null;
                teamSelected = true;
                loadTeamThread();
            }
        });

        // header
        JPanel top = new JPanel(new BorderLayout(16, 0));
        top.setOpaque(false);
        JPanel text = new JPanel();
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.setOpaque(false);
        text.add(Ui.pageTitle("Messages"));
        text.add(Box.createVerticalStrut(3));
        text.add(waitingLabel);
        text.add(Box.createVerticalStrut(3));
        text.add(statusLabel);
        top.add(text, BorderLayout.WEST);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(new JLabel("Filter"));
        actions.add(filterCombo);
        searchField.setColumns(14);
        Ui.placeholder(searchField, "Search conversations…");
        actions.add(searchField);
        actions.add(assignButton);
        actions.add(refreshButton);
        top.add(actions, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);

        // sidebar
        JPanel sidebar = new JPanel();
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
        sidebar.setOpaque(false);
        sidebar.setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 0));
        sidebar.add(Ui.sectionLabel("Guest conversations"));
        sidebar.add(Box.createVerticalStrut(4));
        JScrollPane guestScroll = new JScrollPane(guestList);
        guestScroll.setBorder(BorderFactory.createEmptyBorder());
        guestScroll.getViewport().setBackground(Theme.SURFACE);
        guestScroll.setPreferredSize(new Dimension(300, 260));
        sidebar.add(guestScroll);
        sidebar.add(Box.createVerticalStrut(12));
        sidebar.add(Ui.sectionLabel("Team chat"));
        sidebar.add(Box.createVerticalStrut(4));
        JScrollPane teamScroll = new JScrollPane(teamList);
        teamScroll.setBorder(BorderFactory.createEmptyBorder());
        teamScroll.getViewport().setBackground(Theme.SURFACE);
        teamScroll.setPreferredSize(new Dimension(300, 60));
        sidebar.add(teamScroll);
        sidebar.add(Box.createVerticalGlue());

        JScrollPane sidebarScroll = new JScrollPane(sidebar);
        sidebarScroll.setBorder(BorderFactory.createEmptyBorder());
        sidebarScroll.getViewport().setBackground(Theme.CANVAS);
        sidebarScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sidebarScroll.setPreferredSize(new Dimension(320, 0));

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, sidebarScroll, threadScroll);
        split.setResizeWeight(0.32);
        split.setDividerLocation(320);
        split.setBorder(BorderFactory.createEmptyBorder());
        split.setOpaque(false);
        add(split, BorderLayout.CENTER);

        // input
        inputArea.setLineWrap(true);
        inputArea.setWrapStyleWord(true);
        inputArea.setFont(Theme.font(Font.PLAIN, 13));
        JScrollPane inputScroll = new JScrollPane(inputArea);
        inputScroll.setBorder(BorderFactory.createEmptyBorder());
        inputScroll.setPreferredSize(new Dimension(0, 64));
        Ui.primary(sendButton);
        JPanel input = new JPanel(new BorderLayout(8, 0));
        input.setOpaque(false);
        input.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        input.add(inputScroll, BorderLayout.CENTER);
        input.add(sendButton, BorderLayout.EAST);
        add(input, BorderLayout.SOUTH);

        // wiring
        refreshButton.addActionListener(e -> refresh());
        assignButton.addActionListener(e -> assignSelected());
        sendButton.addActionListener(e -> send());
        inputArea.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyPressed(java.awt.event.KeyEvent e) {
                if (e.getKeyCode() == java.awt.event.KeyEvent.VK_ENTER
                        && (e.getModifiersEx() & java.awt.event.InputEvent.SHIFT_DOWN_MASK) == 0) {
                    e.consume();
                    send();
                }
            }
        });
        filterCombo.addActionListener(e -> applyGuestFilter());
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { applyGuestFilter(); }
            public void removeUpdate(DocumentEvent e) { applyGuestFilter(); }
            public void changedUpdate(DocumentEvent e) { applyGuestFilter(); }
        });

        setPreferredSize(new Dimension(1000, 560));

        poller = new Timer(5_000, e -> refresh());
        poller.setRepeats(true);
        poller.start();

        refresh();
    }

    @Override
    public void onShown() {
        refresh();
    }

    public void refresh() {
        // guest conversations
        Async.runQuietly(() -> {
            List<ChatConversation> list = "All".equals(filterCombo.getSelectedItem())
                    ? services.chat().allConversations(actor)
                    : services.chat().waitingConversations(actor);
            int waiting = services.chat().waitingCount(actor);
            return new Object[]{list, waiting};
        }, data -> {
            @SuppressWarnings("unchecked")
            List<ChatConversation> list = (List<ChatConversation>) data[0];
            int waiting = (Integer) data[1];
            allGuestConversations = list;
            applyGuestFilter();
            waitingLabel.setText(waiting == 0
                    ? "No conversations waiting"
                    : waiting + " conversation" + (waiting == 1 ? "" : "s") + " waiting");
            if (selectedGuest != null) {
                boolean stillThere = allGuestConversations.stream()
                        .anyMatch(c -> c.id() == selectedGuest.id());
                if (!stillThere) {
                    selectedGuest = null;
                    clearThread();
                } else {
                    selectedGuest = allGuestConversations.stream()
                            .filter(c -> c.id() == selectedGuest.id()).findFirst().orElse(selectedGuest);
                    loadGuestThread(selectedGuest);
                }
            }
        }, error -> {
        });

        // team messages
        Async.runQuietly(() -> services.staffChat().messages(actor), rows -> {
            teamMessages = rows;
            if (teamSelected) {
                renderTeamThread(rows);
            }
            updateTeamBadge();
        }, error -> statusLabel.setText("Messages could not be loaded. Check the database and press Refresh."));
    }

    private void applyGuestFilter() {
        String q = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        String filter = (String) filterCombo.getSelectedItem();
        List<ChatConversation> filtered = new ArrayList<>();
        for (ChatConversation c : allGuestConversations) {
            if ("Mine".equals(filter) && (c.assignedTo() == null || c.assignedTo() != actor.id())) {
                continue;
            }
            if (!q.isEmpty()) {
                String hay = ((c.guestName() == null ? "" : c.guestName()) + " "
                        + (c.lastMessage() == null ? "" : c.lastMessage())).toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) {
                    continue;
                }
            }
            filtered.add(c);
        }
        guestModel.clear();
        for (ChatConversation c : filtered) {
            guestModel.addElement(c);
        }
        if (selectedGuest != null) {
            for (int i = 0; i < guestModel.size(); i++) {
                if (guestModel.get(i).id() == selectedGuest.id()) {
                    guestList.setSelectedIndex(i);
                    break;
                }
            }
        }
    }

    private void loadGuestThread(ChatConversation conv) {
        if (conv == null) {
            clearThread();
            return;
        }
        statusLabel.setText("Loading messages…");
        Async.run(this, () -> services.chat().conversationMessages(actor, conv.id()),
                messages -> {
                    renderGuestThread(messages);
                    statusLabel.setText("Select a conversation to read and reply.".equals(statusLabel.getText())
                            ? statusLabel.getText() : "Reply below.");
                });
    }

    private void loadTeamThread() {
        renderTeamThread(teamMessages);
        teamSeen = LocalDateTime.now();
        statusLabel.setText(teamMessages.isEmpty()
                ? "No messages yet. Start the conversation."
                : teamMessages.size() + " message" + (teamMessages.size() == 1 ? "" : "s"));
    }

    private void renderGuestThread(List<ChatMessage> messages) {
        threadPanel.removeAll();
        String lastDay = null;
        String lastSender = null;
        int maxBubble = maxBubbleWidth();
        for (ChatMessage m : messages) {
            String day = dayLabel(m.createdAt());
            if (!Objects.equals(day, lastDay)) {
                threadPanel.add(dateSeparator(day));
                lastDay = day;
                lastSender = null;
            }
            boolean self = "staff".equals(m.senderType());
            String senderKey = m.senderType() + ":" + m.senderName();
            boolean grouped = senderKey.equals(lastSender);
            String senderLabel = grouped ? null
                    : (self ? null : ("ai".equals(m.senderType()) ? m.senderName() + " (AI)" : m.senderName()));
            String avatar = grouped ? null : m.senderName();
            threadPanel.add(MessageBubble.create(m.message(), self, senderLabel, avatar,
                    Ui.dateTime(m.createdAt()), maxBubble));
            lastSender = senderKey;
        }
        threadPanel.add(Box.createVerticalGlue());
        threadPanel.revalidate();
        threadPanel.repaint();
        scrollToBottom();
    }

    private void renderTeamThread(List<StaffChatMessage> messages) {
        threadPanel.removeAll();
        String lastDay = null;
        Integer lastSender = null;
        int maxBubble = maxBubbleWidth();
        for (StaffChatMessage m : messages) {
            String day = dayLabel(m.createdAt());
            if (!Objects.equals(day, lastDay)) {
                threadPanel.add(dateSeparator(day));
                lastDay = day;
                lastSender = null;
            }
            boolean self = isSelf(m);
            Integer senderKey = m.senderId();
            boolean grouped = (senderKey != null && senderKey.equals(lastSender));
            String senderLabel = grouped ? null : (self ? null : m.senderName());
            String avatar = grouped ? null : m.senderName();
            threadPanel.add(MessageBubble.create(m.message(), self, senderLabel, avatar,
                    Ui.dateTime(m.createdAt()), maxBubble));
            lastSender = senderKey;
        }
        threadPanel.add(Box.createVerticalGlue());
        threadPanel.revalidate();
        threadPanel.repaint();
        scrollToBottom();
    }

    private void clearThread() {
        threadPanel.removeAll();
        threadPanel.revalidate();
        threadPanel.repaint();
    }

    private JComponent dateSeparator(String text) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 4));
        p.setOpaque(false);
        JLabel l = new JLabel(text);
        l.setFont(Theme.font(Font.BOLD, 10));
        l.setForeground(Theme.MUTED);
        p.add(l);
        return p;
    }

    private String dayLabel(LocalDateTime dt) {
        if (dt == null) {
            return "";
        }
        LocalDate d = dt.toLocalDate();
        LocalDate today = LocalDate.now();
        if (d.equals(today)) {
            return "Today";
        }
        if (d.equals(today.minusDays(1))) {
            return "Yesterday";
        }
        return d.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH));
    }

    private void scrollToBottom() {
        SwingUtilities.invokeLater(() -> {
            javax.swing.JScrollBar bar = threadScroll.getVerticalScrollBar();
            bar.setValue(bar.getMaximum());
        });
    }

    private int maxBubbleWidth() {
        int viewportWidth = threadScroll.getViewport().getWidth();
        if (viewportWidth <= 0) {
            viewportWidth = 420;
        }
        return Math.max(220, Math.min(460, viewportWidth * 2 / 3));
    }

    private boolean isSelf(StaffChatMessage m) {
        if (actor == null) {
            return false;
        }
        if (m.senderId() != null) {
            return m.senderId().equals(actor.id());
        }
        return m.senderName() != null && m.senderName().equals(actor.fullName());
    }

    private void send() {
        String text = inputArea.getText();
        if (text == null || text.isBlank()) {
            return;
        }
        if (teamSelected) {
            Async.run(this, () -> {
                services.staffChat().send(actor, text);
                return null;
            }, ignored -> {
                inputArea.setText("");
                refresh();
            });
        } else if (selectedGuest != null) {
            int conversationId = selectedGuest.id();
            String senderName = actor.fullName();
            Async.run(this, () -> {
                services.chat().staffReply(actor, conversationId, senderName, text);
                return null;
            }, ignored -> {
                inputArea.setText("");
                refresh();
                loadGuestThread(selectedGuest);
            });
        } else {
            Ui.info(this, "Select a conversation first.");
        }
    }

    private void assignSelected() {
        if (selectedGuest == null) {
            Ui.info(this, "Select a conversation first.");
            return;
        }
        Async.run(this, () -> {
            services.chat().assignConversation(actor, selectedGuest.id(), actor.id());
            return null;
        }, ignored -> refresh());
    }

    private void updateTeamBadge() {
        // team list renderer reads teamMessages via closure? Instead store unread count.
        teamUnread = (int) teamMessages.stream()
                .filter(m -> m.senderId() == null || !m.senderId().equals(actor.id()))
                .filter(m -> teamSeen == null || (m.createdAt() != null && m.createdAt().isAfter(teamSeen)))
                .count();
        teamList.repaint();
    }

    private int teamUnread = 0;

    // ---- renderers ----
    private final class GuestRenderer extends JPanel implements ListCellRenderer<ChatConversation> {
        private final JLabel avatar = new JLabel();
        private final JLabel name = new JLabel();
        private final JLabel preview = new JLabel();
        private final JLabel time = new JLabel();
        private final JLabel status = new JLabel();

        GuestRenderer() {
            setLayout(new BorderLayout(8, 0));
            setOpaque(true);
            JPanel left = new JPanel() {
                @Override
                protected void paintComponent(Graphics g) {
                    super.paintComponent(g);
                    Graphics2D g2 = (Graphics2D) g.create();
                    try {
                        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                        g2.setColor(Theme.ACCENT_SOFT);
                        g2.fillOval(2, 2, 30, 30);
                        g2.setColor(Theme.ACCENT_DARK);
                        g2.setFont(Theme.font(Font.BOLD, 11));
                        String t = avatar.getText();
                        java.awt.FontMetrics fm = g2.getFontMetrics();
                        g2.drawString(t, (34 - fm.stringWidth(t)) / 2, (34 + fm.getAscent() - fm.getDescent()) / 2);
                    } finally {
                        g2.dispose();
                    }
                }
            };
            left.setOpaque(false);
            left.setPreferredSize(new Dimension(34, 34));
            avatar.setVisible(false);
            left.add(avatar);
            add(left, BorderLayout.WEST);

            JPanel center = new JPanel();
            center.setLayout(new BoxLayout(center, BoxLayout.Y_AXIS));
            center.setOpaque(false);
            name.setFont(Theme.font(Font.BOLD, 12));
            name.setForeground(Theme.TEXT);
            preview.setFont(Theme.font(Font.PLAIN, 11));
            preview.setForeground(Theme.MUTED);
            status.setFont(Theme.font(Font.BOLD, 9));
            status.setForeground(Theme.MUTED);
            center.add(name);
            center.add(Box.createVerticalStrut(1));
            center.add(preview);
            center.add(Box.createVerticalStrut(2));
            center.add(status);
            add(center, BorderLayout.CENTER);

            JPanel right = new JPanel();
            right.setLayout(new BoxLayout(right, BoxLayout.Y_AXIS));
            right.setOpaque(false);
            time.setFont(Theme.font(Font.PLAIN, 10));
            time.setForeground(Theme.FAINT);
            time.setAlignmentX(Component.RIGHT_ALIGNMENT);
            right.add(time);
            add(right, BorderLayout.EAST);
            setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends ChatConversation> list,
                                                     ChatConversation value, int index, boolean isSelected,
                                                     boolean cellHasFocus) {
            if (value == null) {
                return this;
            }
            avatar.setText(initials(value.guestName()));
            name.setText(value.guestName() == null ? "Guest" : value.guestName());
            String previewText = value.lastMessage() == null ? "" : value.lastMessage().replaceAll("\\s+", " ").trim();
            preview.setText(previewText.length() > 40 ? previewText.substring(0, 40).trim() + "…" : previewText);
            time.setText(value.updatedAt() == null ? "" : value.updatedAt().format(DateTimeFormatter.ofPattern("HH:mm")));
            String st = ("WAITING_STAFF".equals(value.status()) || value.needsHuman()) ? "Waiting" : "Resolved";
            if (value.priority() >= 2) {
                status.setText(st + "  ·  urgent");
                status.setForeground(Theme.DANGER);
            } else if (value.priority() == 1) {
                status.setText(st + "  ·  group");
                status.setForeground(Theme.AMBER);
            } else {
                status.setText(st);
                status.setForeground(Theme.MUTED);
            }
            setBackground(isSelected ? Theme.ACCENT_SOFT : Theme.SURFACE);
            return this;
        }

        private String initials(String name) {
            if (name == null || name.isBlank()) {
                return "?";
            }
            String[] parts = name.trim().split("\\s+");
            if (parts.length >= 2) {
                return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase(Locale.ROOT);
            }
            return name.trim().substring(0, Math.min(2, name.trim().length())).toUpperCase(Locale.ROOT);
        }
    }

    private final class TeamRenderer extends JPanel implements ListCellRenderer<String> {
        private final JLabel label = new JLabel();
        private final JLabel badge = new JLabel();

        TeamRenderer() {
            setLayout(new BorderLayout(8, 0));
            setOpaque(true);
            label.setFont(Theme.font(Font.BOLD, 12));
            label.setForeground(Theme.TEXT);
            badge.setFont(Theme.font(Font.BOLD, 10));
            badge.setForeground(Color.WHITE);
            badge.setOpaque(true);
            badge.setBackground(Theme.NOTIFICATION);
            badge.setBorder(new EmptyBorder(2, 6, 2, 6));
            add(label, BorderLayout.CENTER);
            add(badge, BorderLayout.EAST);
            setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends String> list, String value,
                                                     int index, boolean isSelected, boolean cellHasFocus) {
            label.setText("Team chat");
            if (teamUnread > 0) {
                badge.setText(String.valueOf(teamUnread));
                badge.setVisible(true);
            } else {
                badge.setVisible(false);
            }
            setBackground(isSelected ? Theme.ACCENT_SOFT : Theme.SURFACE);
            return this;
        }
    }
}