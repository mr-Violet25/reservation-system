package com.sergis.resort.ui;

import javax.swing.JPanel;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * Tab title with a small red dot in its top-right corner while unread activity is waiting.
 * The dot is painted rather than added as a child label so it shows up on the very next
 * repaint, without depending on the tab bar recalculating its layout.
 */
final class BadgeTab extends JPanel {

    private static final int DOT = 6;
    private static final int GAP = 4;

    private final String text;
    private boolean unread;

    BadgeTab(String text) {
        this.text = text;
        setOpaque(false);
        setFont(Theme.font(Font.PLAIN, 13));
        setForeground(Theme.MUTED);
    }

    /** Matches the tab bar's own colour for the selected and unselected states. */
    void setActive(boolean active) {
        setForeground(active ? Theme.ACCENT : Theme.MUTED);
        repaint();
    }

    void markUnread() {
        if (!unread) {
            unread = true;
            repaint();
        }
    }

    void clear() {
        if (unread) {
            unread = false;
            repaint();
        }
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics metrics = getFontMetrics(getFont());
        return new Dimension(metrics.stringWidth(text) + GAP + DOT, metrics.getHeight());
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g.setFont(getFont());
            FontMetrics metrics = g.getFontMetrics();
            g.setColor(getForeground());
            g.drawString(text, 0, metrics.getAscent());

            if (unread) {
                // Anchored to the text box, not the stretched component bounds.
                int right = Math.min(getWidth(), getPreferredSize().width);
                g.setColor(Theme.DANGER);
                g.fillOval(right - DOT, 0, DOT, DOT);
            }
        } finally {
            g.dispose();
        }
    }
}
