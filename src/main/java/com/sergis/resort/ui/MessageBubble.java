package com.sergis.resort.ui;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.Locale;

/**
 * A single Messenger-style chat message: left-aligned grey bubble for the other party,
 * right-aligned accent bubble for the current user, with an avatar and name on the left.
 */
public final class MessageBubble {

    private MessageBubble() {
    }

    public static JComponent create(String text, boolean self, String senderLabel,
                                   String timeText, int maxWidth) {
        return create(text, self, senderLabel, senderLabel, timeText, maxWidth);
    }

    public static JComponent create(String text, boolean self, String senderLabel,
                                   String avatarInitials, String timeText, int maxWidth) {
        int max = Math.max(160, maxWidth);
        JPanel row = new JPanel(new BorderLayout(0, 0));
        row.setOpaque(false);
        row.setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 0));

        JPanel bubble = bubble(text == null ? "" : text, self, max);

        if (self) {
            JPanel column = new JPanel();
            column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));
            column.setOpaque(false);
            bubble.setAlignmentX(Component.RIGHT_ALIGNMENT);
            column.add(bubble);
            if (timeText != null && !timeText.isBlank()) {
                JLabel time = new JLabel(timeText);
                time.setFont(Theme.font(Font.PLAIN, 10));
                time.setForeground(Theme.FAINT);
                time.setAlignmentX(Component.RIGHT_ALIGNMENT);
                column.add(Box.createVerticalStrut(2));
                column.add(time);
            }
            JPanel wrapper = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 0, 0));
            wrapper.setOpaque(false);
            wrapper.add(column);
            row.add(wrapper, BorderLayout.CENTER);
        } else {
            JPanel left = new JPanel(new BorderLayout(8, 0));
            left.setOpaque(false);
            if (avatarInitials != null && !avatarInitials.isBlank()) {
                left.add(avatar(avatarInitials), BorderLayout.WEST);
            } else {
                JPanel spacer = new JPanel();
                spacer.setOpaque(false);
                spacer.setPreferredSize(new Dimension(34, 34));
                spacer.setMinimumSize(new Dimension(34, 34));
                spacer.setMaximumSize(new Dimension(34, 34));
                left.add(spacer, BorderLayout.WEST);
            }

            JPanel column = new JPanel();
            column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));
            column.setOpaque(false);
            if (senderLabel != null && !senderLabel.isBlank()) {
                JLabel name = new JLabel(senderLabel);
                name.setFont(Theme.font(Font.BOLD, 11));
                name.setForeground(Theme.MUTED);
                name.setAlignmentX(Component.LEFT_ALIGNMENT);
                column.add(name);
                column.add(Box.createVerticalStrut(2));
            }
            bubble.setAlignmentX(Component.LEFT_ALIGNMENT);
            column.add(bubble);
            if (timeText != null && !timeText.isBlank()) {
                JLabel time = new JLabel(timeText);
                time.setFont(Theme.font(Font.PLAIN, 10));
                time.setForeground(Theme.FAINT);
                time.setAlignmentX(Component.LEFT_ALIGNMENT);
                column.add(Box.createVerticalStrut(2));
                column.add(time);
            }
            left.add(column, BorderLayout.CENTER);
            row.add(left, BorderLayout.WEST);
        }

        return row;
    }

    private static JPanel bubble(String text, boolean self, int maxWidth) {
        JPanel panel = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                try {
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                            RenderingHints.VALUE_ANTIALIAS_ON);
                    int w = getWidth();
                    int h = getHeight();
                    g2.setColor(self ? Theme.ACCENT : Theme.SURFACE);
                    g2.fillRoundRect(0, 0, w - 1, h - 1, 16, 16);
                    if (!self) {
                        g2.setColor(Theme.BORDER);
                        g2.drawRoundRect(0, 0, w - 1, h - 1, 16, 16);
                    }
                } finally {
                    g2.dispose();
                }
                super.paintComponent(g);
            }
        };
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));

        JTextArea area = new JTextArea(text);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setEditable(false);
        area.setOpaque(false);
        area.setFocusable(false);
        area.setForeground(self ? Color.WHITE : Theme.TEXT);
        area.setFont(Theme.font(Font.PLAIN, 13));
        area.setBorder(BorderFactory.createEmptyBorder());

        // Size the text to its natural width, capped at maxWidth, then wrap.
        area.setLineWrap(false);
        Dimension natural = area.getPreferredSize();
        int width = Math.min(Math.max(natural.width + 4, 24), maxWidth);
        area.setLineWrap(true);
        area.setSize(new Dimension(width, Short.MAX_VALUE));
        Dimension wrapped = area.getPreferredSize();
        area.setPreferredSize(new Dimension(width, Math.max(wrapped.height, area.getFontMetrics(area.getFont()).getHeight())));

        panel.add(area, BorderLayout.CENTER);
        panel.setMaximumSize(new Dimension(maxWidth, Integer.MAX_VALUE));
        return panel;
    }

    private static JComponent avatar(String name) {
        String initials = initials(name);
        JPanel avatar = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                try {
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                            RenderingHints.VALUE_ANTIALIAS_ON);
                    int size = Math.min(getWidth(), getHeight());
                    g2.setColor(Theme.ACCENT_SOFT);
                    g2.fillOval(0, 0, size - 1, size - 1);
                    g2.setColor(Theme.ACCENT_DARK);
                    g2.setFont(Theme.font(Font.BOLD, 12));
                    java.awt.FontMetrics fm = g2.getFontMetrics();
                    int x = (size - fm.stringWidth(initials)) / 2;
                    int y = (size + fm.getAscent() - fm.getDescent()) / 2;
                    g2.drawString(initials, x, y);
                } finally {
                    g2.dispose();
                }
            }
        };
        avatar.setOpaque(false);
        avatar.setPreferredSize(new Dimension(34, 34));
        avatar.setMinimumSize(new Dimension(34, 34));
        avatar.setMaximumSize(new Dimension(34, 34));
        return avatar;
    }

    private static String initials(String name) {
        if (name == null || name.isBlank()) {
            return "?";
        }
        String trimmed = name.trim();
        String[] parts = trimmed.split("\\s+");
        if (parts.length >= 2) {
            return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1))
                    .toUpperCase(Locale.ROOT);
        }
        return trimmed.substring(0, Math.min(2, trimmed.length())).toUpperCase(Locale.ROOT);
    }
}
