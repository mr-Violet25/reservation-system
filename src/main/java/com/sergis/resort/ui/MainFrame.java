package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.Permission;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.AWTEvent;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.GridLayout;
import java.awt.Toolkit;
import java.awt.event.AWTEventListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Main window: an ink navigation rail, a quiet console strip with the date and clock, and a
 * paper workspace. Cards the signed-in role cannot see are never created.
 */
public final class MainFrame extends JFrame {

    private static final List<String> GROUP_ORDER =
            List.of("FRONT DESK", "GUEST MESSAGES", "MANAGEMENT");

    private final Services services;
    private final User user;
    private Runnable logoutAction = () -> {
    };

    private final ReservationsPanel reservationsPanel;
    private final ChatPanel chatPanel;
    private final StaffChatPanel staffChatPanel;
    private final OnlinePoller poller;

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel content = new JPanel(cardLayout);
    private final Map<String, JComponent> cards = new LinkedHashMap<>();
    private final Map<String, NavItem> navItems = new LinkedHashMap<>();
    private final Map<String, String> navLabels = new LinkedHashMap<>();
    private final Map<String, String> navGroups = new LinkedHashMap<>();

    private final JLabel crumbLabel = new JLabel("Today");
    private final JLabel dateLabel = new JLabel();
    private final JLabel clockLabel = new JLabel();
    private final Timer clockTimer;
    private Timer depositTimer;
    private final Timer idleTimer;
    private final AWTEventListener activityListener;
    private long lastActivity = System.currentTimeMillis();
    private String currentKey;

    public MainFrame(Services services, User user) {
        super("Sergi's Beach Resort — Console");
        this.services = services;
        this.user = user;
        setIconImage(Brand.appIcon());

        // Build the panels we will need (permission-gated).
        ReservationsPanel rp = null;
        if (user.role().has(Permission.VIEW_RESERVATIONS)) {
            rp = new ReservationsPanel(services, user);
        }
        reservationsPanel = rp;

        ChatPanel cp = null;
        if (user.role() == Role.FRONT_DESK || user.role() == Role.MANAGER) {
            cp = new ChatPanel(services, user);
        }
        chatPanel = cp;

        StaffChatPanel scp = null;
        if (user.role() == Role.FRONT_DESK || user.role() == Role.MANAGER) {
            scp = new StaffChatPanel(services, user);
        }
        staffChatPanel = scp;

        content.setBackground(Theme.CANVAS);
        content.setBorder(BorderFactory.createEmptyBorder());

        // Register cards in the order the role should meet them.
        addCard("Today", "Today", "FRONT DESK",
                () -> new TodayPanel(services, user), user.role().has(Permission.VIEW_TODAY));
        addCard("Reservations", "Reservations", "FRONT DESK",
                () -> reservationsPanel, reservationsPanel != null);
        addCard("Chat", "Chat", "GUEST MESSAGES",
                () -> chatPanel, chatPanel != null);
        addCard("Staff chat", "Staff chat", "GUEST MESSAGES",
                () -> staffChatPanel, staffChatPanel != null);
        addCard("Calendar", "Calendar", "FRONT DESK",
                () -> new CalendarPanel(services, user), user.role().has(Permission.VIEW_CALENDAR));
        addCard("Guests", "Guests", "FRONT DESK",
                () -> new GuestsPanel(services, user), user.role().has(Permission.VIEW_GUESTS));
        addCard("Rooms", "Rooms", "FRONT DESK",
                () -> new RoomsPanel(services, user), user.role().has(Permission.VIEW_ROOMS));
        addCard("Website", "Website", "MANAGEMENT",
                () -> new WebsitePanel(services, user), user.role().has(Permission.MANAGE_WEBSITE));
        addCard("Reports", "Reports", "MANAGEMENT",
                () -> new ReportsPanel(services, user), user.role().has(Permission.VIEW_REPORTS));
        addCard("Settings", "Settings", "MANAGEMENT",
                () -> new SettingsPanel(services, user), user.role().has(Permission.MANAGE_SETTINGS));
        addCard("Users", "Users", "MANAGEMENT",
                () -> new UsersPanel(services, user), user.role().has(Permission.MANAGE_USERS));
        addCard("Audit log", "Audit log", "MANAGEMENT",
                () -> new AuditPanel(services, user), user.role().has(Permission.VIEW_AUDIT_LOG));

        JPanel mainArea = new JPanel(new BorderLayout());
        mainArea.setBackground(Theme.CANVAS);
        mainArea.add(buildConsoleBar(), BorderLayout.NORTH);
        mainArea.add(content, BorderLayout.CENTER);

        JPanel shell = new JPanel(new BorderLayout());
        shell.setBackground(Theme.CANVAS);
        shell.add(buildSidebar(), BorderLayout.WEST);
        shell.add(mainArea, BorderLayout.CENTER);

        setLayout(new BorderLayout());
        add(shell, BorderLayout.CENTER);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(1240, 780));
        setSize(1420, 900);
        setLocationRelativeTo(null);

        if (!cards.isEmpty()) {
            select(cards.keySet().iterator().next());
        }

        // Background poller.
        if (reservationsPanel != null || chatPanel != null) {
            poller = new OnlinePoller(services, user,
                    reservationsPanel != null ? () -> SwingUtilities.invokeLater(() -> {
                        reservationsPanel.refresh();
                        markUnread("Reservations");
                    }) : null,
                    chatPanel != null ? () -> SwingUtilities.invokeLater(() -> {
                        chatPanel.refresh();
                        markUnread("Chat");
                    }) : null);
            poller.start();
        } else {
            poller = null;
        }

        // An unverified deposit is easy to forget; the rail keeps count until it is reviewed.
        if (navItems.containsKey("Reservations")) {
            depositTimer = new Timer(60_000, e -> refreshDepositBadge());
            depositTimer.setInitialDelay(2_000);
            depositTimer.start();
            refreshDepositBadge();
        }

        clockTimer = new Timer(15_000, e -> updateClock());
        clockTimer.setInitialDelay(0);
        clockTimer.start();
        updateClock();

        // An unattended front-desk PC must not stay signed in as a Manager forever.
        int idleMinutes = services.settings().desktopIdleMinutes();
        if (idleMinutes > 0) {
            activityListener = event -> lastActivity = System.currentTimeMillis();
            Toolkit.getDefaultToolkit().addAWTEventListener(activityListener,
                    AWTEvent.MOUSE_EVENT_MASK | AWTEvent.MOUSE_MOTION_EVENT_MASK
                            | AWTEvent.MOUSE_WHEEL_EVENT_MASK | AWTEvent.KEY_EVENT_MASK);
            idleTimer = new Timer(30_000, e -> lockIfIdle(idleMinutes));
            idleTimer.setInitialDelay(30_000);
            idleTimer.start();
        } else {
            activityListener = null;
            idleTimer = null;
        }

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                clockTimer.stop();
                if (depositTimer != null) {
                    depositTimer.stop();
                }
                if (idleTimer != null) {
                    idleTimer.stop();
                }
                if (activityListener != null) {
                    Toolkit.getDefaultToolkit().removeAWTEventListener(activityListener);
                }
            }
        });
    }

    private void refreshDepositBadge() {
        NavItem reservations = navItems.get("Reservations");
        if (reservations == null || !user.role().has(Permission.RECORD_PAYMENT)) {
            return;
        }
        Async.runQuietly(() -> services.depositClaims().pending(user).size(),
                reservations::setBadge, error -> {
                    // A background count must never interrupt the desk; try again next minute.
                });
    }

    /** Returns to the sign-in screen after the configured idle period. */
    private void lockIfIdle(int minutes) {
        if (System.currentTimeMillis() - lastActivity < minutes * 60_000L) {
            return;
        }
        if (idleTimer != null) {
            idleTimer.stop();
        }
        if (poller != null) {
            poller.stop();
        }
        Ui.info(this, "This screen locked after " + minutes
                + " minutes without activity. Sign in again to continue.");
        logoutAction.run();
    }

    private void addCard(String key, String label, String group,
                         java.util.function.Supplier<JComponent> factory, boolean allowed) {
        if (!allowed) {
            return;
        }
        JComponent component = factory.get();
        if (component == null) {
            return;
        }
        cards.put(key, component);
        content.add(component, key);
        navLabels.put(key, label);
        navGroups.put(key, group);
        navItems.put(key, new NavItem(label));
    }

    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setPreferredSize(new Dimension(270, 0));
        sidebar.setBackground(Theme.SIDEBAR_BG);

        sidebar.add(buildBrand(), BorderLayout.NORTH);

        JPanel nav = new JPanel();
        nav.setLayout(new BoxLayout(nav, BoxLayout.Y_AXIS));
        nav.setOpaque(false);
        nav.setBorder(BorderFactory.createEmptyBorder(4, 0, 10, 0));

        int index = 1;
        for (String group : GROUP_ORDER) {
            List<Map.Entry<String, NavItem>> items = navItems.entrySet().stream()
                    .filter(entry -> group.equals(navGroups.get(entry.getKey())))
                    .toList();
            if (items.isEmpty()) {
                continue;
            }

            JLabel groupLabel = new JLabel(group);
            groupLabel.setFont(Theme.font(Font.BOLD, 10));
            groupLabel.setForeground(Theme.SIDEBAR_MUTED);
            groupLabel.setBorder(BorderFactory.createEmptyBorder(14, 22, 7, 22));
            groupLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
            nav.add(groupLabel);

            for (Map.Entry<String, NavItem> entry : items) {
                NavItem item = entry.getValue();
                item.setIndex(String.format("%02d", index++));
                item.setAlignmentX(Component.LEFT_ALIGNMENT);
                item.addActionListener(e -> select(entry.getKey()));
                nav.add(item);
                nav.add(Box.createVerticalStrut(2));
            }
        }

        JScrollPane scroll = new JScrollPane(nav);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        sidebar.add(scroll, BorderLayout.CENTER);
        sidebar.add(buildSidebarFooter(), BorderLayout.SOUTH);
        return sidebar;
    }

    private JPanel buildBrand() {
        JPanel brand = new JPanel();
        brand.setLayout(new BoxLayout(brand, BoxLayout.Y_AXIS));
        brand.setOpaque(false);
        brand.setBorder(BorderFactory.createEmptyBorder(24, 22, 18, 22));

        JPanel row = new JPanel();
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel tile = new JLabel(Brand.mark(30, Theme.SIDEBAR_BG));
        tile.setOpaque(true);
        tile.setBackground(Theme.SIDEBAR_TEXT);
        tile.setBorder(BorderFactory.createEmptyBorder(7, 7, 7, 7));
        tile.putClientProperty("JComponent.roundRect", true);
        tile.setAlignmentY(Component.CENTER_ALIGNMENT);

        JPanel names = new JPanel();
        names.setLayout(new BoxLayout(names, BoxLayout.Y_AXIS));
        names.setOpaque(false);
        JLabel name = new JLabel("Sergi's");
        name.setFont(Theme.display(Font.PLAIN, 23));
        name.setForeground(Theme.SIDEBAR_TEXT);
        name.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel sub = new JLabel("BEACH RESORT");
        sub.setFont(Theme.font(Font.BOLD, 8));
        sub.setForeground(Theme.SIDEBAR_MUTED);
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);
        names.add(name);
        names.add(Box.createVerticalStrut(1));
        names.add(sub);

        row.add(tile);
        row.add(Box.createHorizontalStrut(12));
        row.add(names);
        row.add(Box.createHorizontalGlue());
        brand.add(row);
        brand.add(Box.createVerticalStrut(16));

        JLabel coordinates = new JLabel("11.0720° N  ·  124.3829° E");
        coordinates.setFont(Theme.mono(Font.PLAIN, 9));
        coordinates.setForeground(Theme.SIDEBAR_MUTED);
        coordinates.setAlignmentX(Component.LEFT_ALIGNMENT);
        brand.add(coordinates);
        return brand;
    }

    private JPanel buildSidebarFooter() {
        JPanel footer = new JPanel();
        footer.setLayout(new BoxLayout(footer, BoxLayout.Y_AXIS));
        footer.setOpaque(false);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.SIDEBAR_LINE),
                BorderFactory.createEmptyBorder(16, 22, 20, 22)));

        JPanel identity = new JPanel();
        identity.setLayout(new BoxLayout(identity, BoxLayout.X_AXIS));
        identity.setOpaque(false);
        identity.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel avatar = new JLabel(initials(user.fullName()));
        avatar.setFont(Theme.display(Font.PLAIN, 14));
        avatar.setForeground(Theme.SIDEBAR_BG);
        avatar.setOpaque(true);
        avatar.setBackground(Theme.SIDEBAR_TEXT);
        avatar.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        avatar.putClientProperty("JComponent.roundRect", true);
        avatar.setAlignmentY(Component.CENTER_ALIGNMENT);

        JPanel identityText = new JPanel();
        identityText.setLayout(new BoxLayout(identityText, BoxLayout.Y_AXIS));
        identityText.setOpaque(false);
        JLabel name = new JLabel(user.fullName());
        name.setFont(Theme.font(Font.BOLD, 12));
        name.setForeground(Theme.SIDEBAR_TEXT);
        name.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel role = new JLabel(UserDialog.roleLabel(user.role()).toUpperCase(Locale.ROOT));
        role.setFont(Theme.font(Font.BOLD, 8));
        role.setForeground(Theme.ACCENT_SOFT);
        role.setAlignmentX(Component.LEFT_ALIGNMENT);
        identityText.add(name);
        identityText.add(Box.createVerticalStrut(2));
        identityText.add(role);

        identity.add(avatar);
        identity.add(Box.createHorizontalStrut(11));
        identity.add(identityText);
        identity.add(Box.createHorizontalGlue());
        footer.add(identity);
        footer.add(Box.createVerticalStrut(14));

        JButton changePassword = sidebarLink("Change password");
        changePassword.addActionListener(e -> changePassword());
        JButton logout = sidebarLink("Sign out");
        logout.addActionListener(e -> {
            if (Ui.confirm(this, "Sign out and return to the sign-in screen?", "Sign out")) {
                logoutAction.run();
            }
        });
        footer.add(changePassword);
        footer.add(Box.createVerticalStrut(2));
        footer.add(logout);
        return footer;
    }

    private static JButton sidebarLink(String text) {
        JButton button = new JButton(text);
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setFont(Theme.font(Font.PLAIN, 11));
        button.setForeground(new Color(0xCF, 0xDD, 0xD5));
        button.setBackground(Theme.SIDEBAR_BG);
        button.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        button.setFocusPainted(false);
        button.setContentAreaFilled(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setAlignmentX(Component.LEFT_ALIGNMENT);
        button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        button.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                button.setForeground(Theme.SIDEBAR_TEXT);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                button.setForeground(new Color(0xCF, 0xDD, 0xD5));
            }
        });
        return button;
    }

    private JComponent buildConsoleBar() {
        JPanel bar = new JPanel(new BorderLayout(16, 0)) {
            @Override
            protected void paintComponent(Graphics graphics) {
                graphics.setColor(Theme.SIDEBAR_BG);
                graphics.fillRect(0, 0, getWidth(), getHeight());
                graphics.setColor(Theme.SIDEBAR_LINE);
                graphics.fillRect(0, getHeight() - 1, getWidth(), 1);
            }
        };
        bar.setOpaque(false);
        bar.setBorder(BorderFactory.createEmptyBorder(0, 26, 0, 26));
        bar.setPreferredSize(new Dimension(0, 54));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        left.setOpaque(false);
        JLabel dot = new JLabel("●");
        dot.setFont(Theme.font(Font.PLAIN, 9));
        dot.setForeground(Theme.ACCENT);
        JLabel console = new JLabel("SERGI'S CONSOLE");
        console.setFont(Theme.font(Font.BOLD, 9));
        console.setForeground(Theme.SIDEBAR_MUTED);
        console.setBorder(BorderFactory.createEmptyBorder(0, 9, 0, 11));
        JLabel slash = new JLabel("/");
        slash.setFont(Theme.font(Font.PLAIN, 12));
        slash.setForeground(Theme.SIDEBAR_MUTED);
        slash.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 11));
        crumbLabel.setFont(Theme.display(Font.PLAIN, 17));
        crumbLabel.setForeground(Theme.SIDEBAR_TEXT);
        left.add(dot);
        left.add(console);
        left.add(slash);
        left.add(crumbLabel);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        right.setOpaque(false);
        dateLabel.setFont(Theme.font(Font.BOLD, 9));
        dateLabel.setForeground(Theme.SIDEBAR_MUTED);
        dateLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 14));
        JPanel divider = new JPanel() {
            @Override
            protected void paintComponent(Graphics graphics) {
                graphics.setColor(Theme.SIDEBAR_LINE);
                graphics.fillRect(0, 0, 1, getHeight());
            }
        };
        divider.setOpaque(false);
        divider.setPreferredSize(new Dimension(15, 14));
        clockLabel.setFont(Theme.mono(Font.BOLD, 13));
        clockLabel.setForeground(Theme.SIDEBAR_TEXT);
        JLabel zone = new JLabel("PHT");
        zone.setFont(Theme.font(Font.BOLD, 8));
        zone.setForeground(Theme.SIDEBAR_MUTED);
        zone.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 0));
        right.add(dateLabel);
        right.add(divider);
        right.add(clockLabel);
        right.add(zone);

        bar.add(left, BorderLayout.WEST);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    private void updateClock() {
        LocalDateTime now = LocalDateTime.now();
        dateLabel.setText(now.format(DateTimeFormatter.ofPattern("EEE · MMM d", Locale.ENGLISH))
                .toUpperCase(Locale.ROOT));
        clockLabel.setText(now.format(DateTimeFormatter.ofPattern("HH:mm")));
    }

    private static String initials(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "S";
        }
        String[] parts = fullName.trim().split("\\s+");
        StringBuilder initials = new StringBuilder();
        for (String part : parts) {
            if (!part.isEmpty() && initials.length() < 2) {
                initials.append(Character.toUpperCase(part.charAt(0)));
            }
        }
        return initials.toString();
    }

    public void setLogoutAction(Runnable logoutAction) {
        this.logoutAction = logoutAction;
    }

    private void select(String key) {
        if (key == null || !cards.containsKey(key)) {
            return;
        }
        if (currentKey != null && currentKey.equals(key)) {
            return;
        }
        if (currentKey != null) {
            NavItem previous = navItems.get(currentKey);
            if (previous != null) {
                previous.setActive(false);
            }
        }
        currentKey = key;
        NavItem item = navItems.get(key);
        if (item != null) {
            item.setActive(true);
            item.setUnread(false);
        }
        crumbLabel.setText(navLabels.getOrDefault(key, key));
        cardLayout.show(content, key);

        JComponent component = cards.get(key);
        if (component instanceof Refreshable refreshable) {
            refreshable.onShown();
        }
    }

    private void markUnread(String key) {
        if (key.equals(currentKey)) {
            return;
        }
        NavItem item = navItems.get(key);
        if (item != null) {
            item.setUnread(true);
        }
    }

    private void changePassword() {
        JPasswordField current = new JPasswordField(16);
        JPasswordField next = new JPasswordField(16);
        JPasswordField confirm = new JPasswordField(16);
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
        panel.add(Ui.sectionLabel("Current password"));
        panel.add(Box.createVerticalStrut(4));
        panel.add(current);
        panel.add(Box.createVerticalStrut(10));
        panel.add(Ui.sectionLabel("New password · at least 8 characters"));
        panel.add(Box.createVerticalStrut(4));
        panel.add(next);
        panel.add(Box.createVerticalStrut(10));
        panel.add(Ui.sectionLabel("Confirm new password"));
        panel.add(Box.createVerticalStrut(4));
        panel.add(confirm);

        int choice = javax.swing.JOptionPane.showConfirmDialog(this, panel, "Change password",
                javax.swing.JOptionPane.OK_CANCEL_OPTION, javax.swing.JOptionPane.PLAIN_MESSAGE);
        if (choice != javax.swing.JOptionPane.OK_OPTION) {
            return;
        }
        if (!java.util.Arrays.equals(next.getPassword(), confirm.getPassword())) {
            Ui.info(this, "The new passwords do not match.");
            return;
        }

        String currentPassword = new String(current.getPassword());
        String newPassword = new String(next.getPassword());
        Async.run(getRootPane(), () -> {
            services.auth().changePassword(user, currentPassword, newPassword);
            return null;
        }, ignored -> Ui.info(this, "Your password has been changed."));
    }
}
