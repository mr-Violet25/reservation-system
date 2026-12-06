package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.StaffChatMessage;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Internal staff chat: Front Desk and Manager message each other. */
public final class StaffChatPanel extends JPanel implements Refreshable {

    private static final Logger LOG = Logger.getLogger(StaffChatPanel.class.getName());

    private final Services services;
    private final User actor;

    private final JPanel messageListPanel = new JPanel();
    private final JScrollPane messageScroll = new JScrollPane(messageListPanel);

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
        text.add(Ui.pageTitle("Staff chat"));
        text.add(Box.createVerticalStrut(3));
        text.add(Ui.pageSubtitle("Front desk and manager messages"));
        text.add(Box.createVerticalStrut(3));
        text.add(statusLabel);
        top.add(text, BorderLayout.WEST);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(refreshButton);
        top.add(actions, BorderLayout.EAST);

        add(top, BorderLayout.NORTH);
        add(messageScroll, BorderLayout.CENTER);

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
            renderMessages(rows);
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

    private void renderMessages(List<StaffChatMessage> messages) {
        messageListPanel.removeAll();
        int maxBubble = maxBubbleWidth();
        for (StaffChatMessage m : messages) {
            boolean self = isSelf(m);
            String sender = self ? null : m.senderName();
            messageListPanel.add(MessageBubble.create(
                    m.message(), self, null, sender, Ui.dateTime(m.createdAt()), maxBubble));
        }
        messageListPanel.add(Box.createVerticalGlue());
        messageListPanel.revalidate();
        messageListPanel.repaint();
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
}
