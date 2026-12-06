package com.sergis.resort.ui;

import javax.swing.ImageIcon;
import javax.swing.JPanel;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * Startup window. The database connection is opened after this paints, so a slow or missing
 * MySQL is not an empty desktop with a frozen task bar — the screen says what it is doing.
 */
public final class Splash extends JWindow {

    private static final int WIDTH = 480;
    private static final int HEIGHT = 264;

    private final SplashPanel panel = new SplashPanel();
    private final Timer ticker;

    private Splash() {
        setAlwaysOnTop(true);
        panel.setPreferredSize(new Dimension(WIDTH, HEIGHT));
        setContentPane(panel);
        setSize(WIDTH, HEIGHT);
        setLocationRelativeTo(null);
        ticker = new Timer(40, e -> panel.tick());
    }

    /** Shows the window on the event dispatch thread and returns it. */
    public static Splash show(String message) {
        final Splash[] holder = new Splash[1];
        onEdt(() -> {
            Splash splash = new Splash();
            splash.panel.message = message;
            splash.setVisible(true);
            splash.ticker.start();
            holder[0] = splash;
        });
        return holder[0];
    }

    public void message(String message) {
        onEdt(() -> {
            panel.message = message;
            panel.repaint();
        });
    }

    public void close() {
        onEdt(() -> {
            ticker.stop();
            setVisible(false);
            dispose();
        });
    }

    private static void onEdt(Runnable work) {
        if (SwingUtilities.isEventDispatchThread()) {
            work.run();
            return;
        }
        try {
            SwingUtilities.invokeAndWait(work);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.lang.reflect.InvocationTargetException e) {
            java.util.logging.Logger.getLogger(Splash.class.getName())
                    .log(java.util.logging.Level.WARNING, "Splash screen update failed", e);
        }
    }

    /** Ink panel with the wordmark, the current step and a quietly moving progress line. */
    private static final class SplashPanel extends JPanel {

        private String message = "";
        private int offset;

        SplashPanel() {
            setOpaque(false);
            setLayout(null);
        }

        void tick() {
            int travel = Math.max(1, getWidth() - 148);
            offset = (offset + 5) % travel;
            repaint();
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
                g.setColor(Theme.SIDEBAR_BG);
                g.fillRect(0, 0, width, height);
                g.setColor(Theme.ACCENT);
                g.fillRect(0, 0, width, 3);

                // Tide lines, echoing the sign-in brand panel.
                g.setStroke(new BasicStroke(1f));
                g.setColor(new Color(233, 142, 108, 40));
                g.drawOval(width - 180, height - 210, 320, 320);
                g.setColor(new Color(233, 142, 108, 24));
                g.drawOval(width - 122, height - 152, 204, 204);

                ImageIcon mark = Brand.mark(42, Theme.SIDEBAR_TEXT);
                g.drawImage(mark.getImage(), 34, 36, null);

                g.setFont(Theme.display(Font.PLAIN, 26));
                g.setColor(Theme.SIDEBAR_TEXT);
                g.drawString("Sergi's", 92, 64);

                g.setFont(Theme.font(Font.BOLD, 8));
                g.setColor(Theme.SIDEBAR_MUTED);
                g.drawString("BEACH RESORT  ·  PALOMPON, LEYTE", 93, 82);

                g.setFont(Theme.display(Font.ITALIC, 21));
                g.setColor(Theme.ACCENT_SOFT);
                g.drawString("Reservation Console", 34, 150);

                g.setColor(Theme.SIDEBAR_LINE);
                g.fillRect(34, 174, width - 68, 1);

                g.setFont(Theme.font(Font.PLAIN, 12));
                g.setColor(Theme.SIDEBAR_MUTED);
                g.drawString(message, 34, 204);

                int travel = Math.max(1, width - 148);
                g.setColor(Theme.SIDEBAR_HOVER);
                g.fillRoundRect(34, height - 34, travel, 3, 3, 3);
                g.setColor(Theme.ACCENT);
                g.fillRoundRect(34 + offset, height - 34, 80, 3, 3, 3);

                g.setFont(Theme.font(Font.PLAIN, 10));
                g.setColor(Theme.SIDEBAR_MUTED);
                g.drawString("Version " + AppInfo.VERSION, width - 104, height - 18);
            } finally {
                g.dispose();
            }
        }
    }
}
