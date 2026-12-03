package com.sergis.resort.ui;

import javax.swing.JButton;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/**
 * One row of the ink navigation rail: a small numeral, the destination name, and an optional
 * unread dot. Painting it directly keeps the active tide-line crisp and avoids the stock
 * button chrome fighting the dark rail.
 */
final class NavItem extends JButton {

    static final int ROW_HEIGHT = 42;

    private final String label;
    private String index = "";
    private boolean active;
    private boolean unread;
    private int badge;
    private boolean hovered;

    NavItem(String label) {
        super(label);
        this.label = label;
        setText(null);
        setFocusPainted(false);
        setContentAreaFilled(false);
        setBorderPainted(false);
        setOpaque(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setPreferredSize(new Dimension(240, ROW_HEIGHT));
        setMaximumSize(new Dimension(Integer.MAX_VALUE, ROW_HEIGHT));
        setMinimumSize(new Dimension(120, ROW_HEIGHT));
        getAccessibleContext().setAccessibleName(label);
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                hovered = true;
                repaint();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hovered = false;
                repaint();
            }
        });
    }

    void setIndex(String index) {
        this.index = index;
        repaint();
    }

    String label() {
        return label;
    }

    void setActive(boolean active) {
        if (this.active != active) {
            this.active = active;
            repaint();
        }
    }

    void setUnread(boolean unread) {
        if (this.unread != unread) {
            this.unread = unread;
            repaint();
        }
    }

    /** A count that needs action, such as deposits waiting to be verified. */
    void setBadge(int badge) {
        int next = Math.max(0, badge);
        if (this.badge != next) {
            this.badge = next;
            getAccessibleContext().setAccessibleDescription(
                    next == 0 ? null : next + " waiting");
            repaint();
        }
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int width = getWidth();
            int height = getHeight();

            if (active) {
                g.setColor(Theme.SIDEBAR_ACTIVE);
                g.fillRect(0, 0, width, height);
                g.setColor(Theme.ACCENT);
                g.fillRect(0, 0, 3, height);
            } else if (hovered || getModel().isRollover()) {
                g.setColor(Theme.SIDEBAR_HOVER);
                g.fillRect(0, 0, width, height);
            }

            int baseline = (height - g.getFontMetrics(Theme.display(Font.PLAIN, 12)).getHeight()) / 2
                    + g.getFontMetrics(Theme.display(Font.PLAIN, 12)).getAscent();

            g.setFont(Theme.display(Font.PLAIN, 12));
            g.setColor(active ? Theme.ACCENT_SOFT : Theme.SIDEBAR_MUTED);
            g.drawString(index, 20, baseline);

            Font textFont = Theme.font(active ? Font.BOLD : Font.PLAIN, 13);
            g.setFont(textFont);
            FontMetrics metrics = g.getFontMetrics(textFont);
            g.setColor(active ? Color.WHITE : Theme.SIDEBAR_TEXT);
            int textBaseline = (height - metrics.getHeight()) / 2 + metrics.getAscent();
            g.drawString(label, 52, textBaseline);

            if (badge > 0) {
                String text = badge > 99 ? "99+" : String.valueOf(badge);
                Font badgeFont = Theme.font(Font.BOLD, 10);
                FontMetrics badgeMetrics = g.getFontMetrics(badgeFont);
                int pillWidth = Math.max(18, badgeMetrics.stringWidth(text) + 10);
                int pillHeight = 17;
                int x = width - pillWidth - 14;
                int y = (height - pillHeight) / 2;
                g.setFont(badgeFont);
                g.setColor(Theme.ACCENT);
                g.fillRoundRect(x, y, pillWidth, pillHeight, pillHeight, pillHeight);
                g.setColor(Color.WHITE);
                g.drawString(text, x + (pillWidth - badgeMetrics.stringWidth(text)) / 2,
                        y + (pillHeight - badgeMetrics.getHeight()) / 2 + badgeMetrics.getAscent());
            } else if (unread) {
                g.setColor(Theme.ACCENT);
                g.fillOval(width - 22, height / 2 - 3, 6, 6);
            }

            if (hasFocus() && !active) {
                g.setColor(new Color(0xF7, 0xE4, 0xDB, 70));
                g.setStroke(new BasicStroke(1f));
                g.drawRoundRect(8, 6, width - 17, height - 13, 6, 6);
            }
        } finally {
            g.dispose();
        }
    }
}
