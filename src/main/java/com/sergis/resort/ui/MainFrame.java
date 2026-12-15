package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.Permission;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import com.sergis.resort.service.AccessDeniedException;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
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
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.AWTEventListener;
import java.awt.event.KeyEvent;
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
 * Main window: an ink navigation rail, a paper workspace with the date and clock set quietly in
 * its upper-right corner, and no header bar between them. Cards the signed-in role cannot see
 * are never created.
 */
public final class MainFrame extends JFrame {

    private static final List<String> GROUP_ORDER =
            List.of("FRONT DESK", "GUEST MESSAGES", "MANAGEMENT");

    /** Dark teal ink for the date and clock, so they read against the paper canvas. */
    private static final Color CLOCK_INK = new Color(0x09, 0x2D, 0x27);

    private final Services services;
    private final User user;
    private Runnable logoutAction = () -> {
    };

    private final ReservationsPanel reservationsPanel;
    private final ChatPanel chatPanel;
    private final OnlinePoller poller;

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel content = new JPanel(cardLayout);
    private final Map<String, JComponent> cards = new LinkedHashMap<>();
    private final Map<String, NavItem> navItems = new LinkedHashMap<>();
    private final Map<String, String> navGroups = new LinkedHashMap<>();

    private final JLabel dateLabel = new JLabel();
    private final JLabel clockLabel = new JLabel();
    private final Timer clockTimer;
    private Timer badgeTimer;
    /** Online bookings that arrived while the desk was looking at another screen. */
    private int unreadOnlineReservations;
    /** Pending deposit claims seen on the last badge refresh, for new-deposit alerts. */
    private int lastPendingDeposits = -1;
    /** Staff chat messages newer than sign-in or the last time that screen was opened. */
    private LocalDateTime staffChatSeen = LocalDateTime.now();
    private final Timer idleTimer;
    private final AWTEventListener activityListener;
    private long lastActivity = System.currentTimeMillis();
    private String currentKey;
    /** Set once the account behind this session was deactivated or re-roled. */
    private boolean sessionEnded;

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

        content.setBackground(Theme.CANVAS);
        content.setBorder(BorderFactory.createEmptyBorder());

        // Register cards in the order the role should meet them.
        addCard("Today", "Today", "FRONT DESK",
                () -> new TodayPanel(services, user), user.role().has(Permission.VIEW_TODAY));
        addCard("Reservations", "Reservations", "FRONT DESK",
                () -> reservationsPanel, reservationsPanel != null);
        addCard("Chat", "Messages", "GUEST MESSAGES",
                () -> chatPanel, chatPanel != null);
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

        installMenuBar();

        JPanel mainArea = new JPanel(new BorderLayout());
        mainArea.setBackground(Theme.CANVAS);
        mainArea.add(buildClockLine(), BorderLayout.NORTH);
        mainArea.add(content, BorderLayout.CENTER);

        JPanel shell = new JPanel(new BorderLayout());
        shell.setBackground(Theme.CANVAS);
        shell.add(buildSidebar(), BorderLayout.WEST);
        shell.add(mainArea, BorderLayout.CENTER);

        setLayout(new BorderLayout());
        add(shell, BorderLayout.CENTER);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        // getMaximumWindowBounds excludes the taskbar, unlike the screen size. Without this
        // clamp a 900px console runs under the taskbar on a 768p or 900p laptop.
        Rectangle usable = GraphicsEnvironment.getLocalGraphicsEnvironment()
                .getMaximumWindowBounds();
        setMinimumSize(new Dimension(Math.min(1240, usable.width),
                Math.min(700, usable.height)));
        setSize(Math.min(1420, usable.width), Math.min(900, usable.height));
        setLocationRelativeTo(null);

        if (!cards.isEmpty()) {
            select(cards.keySet().iterator().next());
        }

        // Background poller.
        if (reservationsPanel != null || chatPanel != null) {
            poller = new OnlinePoller(services, user,
                    reservationsPanel != null ? count -> SwingUtilities.invokeLater(() -> {
                        reservationsPanel.refresh();
                        if (!"Reservations".equals(currentKey)) {
                            unreadOnlineReservations += count;
                            javax.swing.JOptionPane.showMessageDialog(MainFrame.this,
                                    count + " new online reservation" + (count == 1 ? "" : "s")
                                            + " received.",
                                    "New online booking", javax.swing.JOptionPane.INFORMATION_MESSAGE);
                        }
                        refreshReservationBadge();
                    }) : null,
                    chatPanel != null ? () -> SwingUtilities.invokeLater(() -> {
                        chatPanel.refresh();
                        refreshChatBadge();
                        if (!"Chat".equals(currentKey)) {
                            javax.swing.JOptionPane.showMessageDialog(MainFrame.this,
                                    "A new guest message arrived.",
                                    "New message", javax.swing.JOptionPane.INFORMATION_MESSAGE);
                        }
                    }) : null);
            poller.start();
        } else {
            poller = null;
        }

        // The rail keeps a live count of unread messages and pending work until it is handled.
        if (!navItems.isEmpty()) {
            badgeTimer = new Timer(5_000, e -> {
                refreshBadges();
                checkSession();
            });
            badgeTimer.setInitialDelay(1_000);
            badgeTimer.start();
            refreshBadges();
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
                if (badgeTimer != null) {
                    badgeTimer.stop();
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

    private void refreshBadges() {
        refreshTodayBadge();
        refreshReservationBadge();
        refreshRoomsBadge();
        refreshChatBadge();
    }

    /**
     * A manager may deactivate an account or change its role while that person is signed in,
     * and this console holds a snapshot of the user. The account is re-read on the same
     * five-second beat as the badges, and the session ends when it no longer matches. A
     * database hiccup must not sign anyone out, so only an authorization failure counts.
     */
    private void checkSession() {
        if (sessionEnded) {
            return;
        }
        Async.runQuietly(() -> services.auth().revalidate(user), fresh -> {
        }, error -> {
            if (error instanceof AccessDeniedException) {
                endSession();
            }
        });
    }

    /** Stops the background work and returns to the sign-in screen. */
    private void endSession() {
        if (sessionEnded) {
            return;
        }
        sessionEnded = true;
        if (poller != null) {
            poller.stop();
        }
        if (badgeTimer != null) {
            badgeTimer.stop();
        }
        if (idleTimer != null) {
            idleTimer.stop();
        }
        Ui.info(this, "Your account was changed by a manager. Sign in again to continue.");
        logoutAction.run();
    }

    /**
     * Unverified deposits plus online bookings that arrived since this screen was last seen.
     * A background count must never interrupt the desk; failures wait for the next tick.
     */
    private void refreshReservationBadge() {
        NavItem item = navItems.get("Reservations");
        if (item == null) {
            return;
        }
        if (!user.role().has(Permission.RECORD_PAYMENT)) {
            item.setBadge(unreadOnlineReservations);
            return;
        }
        Async.runQuietly(() -> services.depositClaims().pending(user).size(),
                pending -> {
                    if (lastPendingDeposits >= 0 && pending > lastPendingDeposits) {
                        int newCount = pending - lastPendingDeposits;
                        javax.swing.JOptionPane.showMessageDialog(MainFrame.this,
                                newCount + " new online deposit" + (newCount == 1 ? "" : "s")
                                        + " received.",
                                "New online deposit", javax.swing.JOptionPane.INFORMATION_MESSAGE);
                    }
                    lastPendingDeposits = pending;
                    item.setBadge(pending + unreadOnlineReservations);
                },
                error -> {
                });
    }

    /** Arrivals waiting for check-in, counted from today's snapshot. */
    private void refreshTodayBadge() {
        NavItem item = navItems.get("Today");
        if (item == null) {
            return;
        }
        if (!user.role().has(Permission.VIEW_TODAY)) {
            item.setBadge(0);
            return;
        }
        Async.runQuietly(() -> {
            com.sergis.resort.service.TodaySnapshot snapshot = services.reservations().today(user);
            return snapshot.arrivals().size();
        }, item::setBadge, error -> {
        });
    }

    /** Rooms that still need housekeeping attention. */
    private void refreshRoomsBadge() {
        NavItem item = navItems.get("Rooms");
        if (item == null) {
            return;
        }
        if (!user.role().has(Permission.VIEW_ROOMS)) {
            item.setBadge(0);
            return;
        }
        Async.runQuietly(() -> {
            int pending = 0;
            for (com.sergis.resort.service.HousekeepingService.RoomReadiness readiness
                    : services.housekeeping().list(user)) {
                if (readiness.status() != com.sergis.resort.model.HousekeepingStatus.CLEAN
                        && readiness.status() != com.sergis.resort.model.HousekeepingStatus.INSPECTED) {
                    pending++;
                }
            }
            return pending;
        }, item::setBadge, error -> {
        });
    }

    /** Conversations still waiting for a staff reply, counted server-side. */
    private void refreshChatBadge() {
        NavItem item = navItems.get("Chat");
        if (item == null) {
            return;
        }
        Async.runQuietly(() -> services.chat().waitingCount(user), item::setBadge, error -> {
        });
    }

    /** Teammate messages that arrived after this screen was last opened. */
    private void refreshStaffChatBadge() {
        NavItem item = navItems.get("Staff chat");
        if (item == null) {
            return;
        }
        // The messages are on screen, so nothing on this screen is unread.
        if ("Staff chat".equals(currentKey)) {
            staffChatSeen = LocalDateTime.now();
            item.setBadge(0);
            return;
        }
        LocalDateTime seen = staffChatSeen;
        Async.runQuietly(() -> services.staffChat().messages(user), messages -> {
            int unread = (int) messages.stream()
                    .filter(message -> message.senderId() == null
                            || message.senderId() != user.id())
                    .filter(message -> seen == null || (message.createdAt() != null
                            && message.createdAt().isAfter(seen)))
                    .count();
                    
            item.setBadge(unread);
        }, error -> {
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

    /**
     * A single quiet clock line: no bar, no background, just the date and time sitting in the
     * upper-right of the workspace and aligned with the cards below it. Date, time and zone all
     * share one size and weight, and are pinned to a shared text baseline so the line reads as
     * one unit instead of a stack of mismatched labels.
     */
    private JComponent buildClockLine() {
        JPanel line = new JPanel();
        line.setLayout(new BoxLayout(line, BoxLayout.X_AXIS));
        line.setOpaque(false);
        line.setBorder(BorderFactory.createEmptyBorder(18, 26, 4, 26));

        dateLabel.setFont(Theme.font(Font.PLAIN, 12));
        dateLabel.setForeground(CLOCK_INK);
        clockLabel.setFont(Theme.mono(Font.BOLD, 12));
        clockLabel.setForeground(CLOCK_INK);
        JLabel zone = new JLabel("PHT");
        zone.setFont(Theme.font(Font.PLAIN, 12));
        zone.setForeground(CLOCK_INK);
        zone.setBorder(BorderFactory.createEmptyBorder(0, 5, 0, 0));

        line.add(Box.createHorizontalGlue());
        line.add(dateLabel);
        line.add(Box.createHorizontalStrut(12));
        line.add(clockLabel);
        line.add(zone);

        alignOnBaseline(dateLabel);
        alignOnBaseline(clockLabel);
        alignOnBaseline(zone);
        return line;
    }

    /**
     * Anchors a label in a horizontal box on its text baseline, so labels set in different font
     * sizes line up exactly instead of being centred on mismatched heights.
     */
    private static void alignOnBaseline(JLabel label) {
        FontMetrics metrics = label.getFontMetrics(label.getFont());
        int height = label.getPreferredSize().height;
        if (height <= 0) {
            return;
        }
        label.setAlignmentY((label.getInsets().top + metrics.getAscent()) / (float) height);
    }

    private void updateClock() {
        LocalDateTime now = LocalDateTime.now();
        dateLabel.setText(now.format(DateTimeFormatter.ofPattern("EEE · MMM d", Locale.ENGLISH))
                .toUpperCase(Locale.ROOT));
        clockLabel.setText(now.format(DateTimeFormatter.ofPattern("h:mm a")));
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
        }
        cardLayout.show(content, key);

        // Opening a screen clears the notifications that screen represents.
        if ("Reservations".equals(key) && unreadOnlineReservations > 0) {
            unreadOnlineReservations = 0;
            refreshReservationBadge();
        }
        JComponent component = cards.get(key);
        if (component instanceof Refreshable refreshable) {
            refreshable.onShown();
        }
    }

    /**
     * The menu bar a desktop application is expected to have: the same destinations as the rail,
     * the account actions, and the Help documents. It is built from the cards this role may see,
     * so it never offers a screen the user cannot open.
     */
    private void installMenuBar() {
        JMenuBar bar = new JMenuBar();
        bar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.SIDEBAR_LINE));
        bar.add(buildFileMenu());
        JMenu view = buildViewMenu();
        if (view.getItemCount() > 0) {
            bar.add(view);
        }
        bar.add(buildAccountMenu());
        bar.add(buildHelpMenu());
        setJMenuBar(bar);
    }

    private JMenu buildFileMenu() {
        JMenu file = new JMenu("File");
        file.setMnemonic(KeyEvent.VK_F);

        JMenuItem refresh = new JMenuItem("Refresh this screen");
        refresh.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0));
        refresh.addActionListener(e -> refreshCurrent());
        file.add(refresh);
        file.addSeparator();

        JMenuItem exit = new JMenuItem("Exit");
        exit.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_Q, menuShortcut()));
        exit.addActionListener(e -> requestExit());
        file.add(exit);
        return file;
    }

    private JMenu buildViewMenu() {
        JMenu view = new JMenu("View");
        view.setMnemonic(KeyEvent.VK_V);
        int index = 0;
        for (Map.Entry<String, NavItem> entry : navItems.entrySet()) {
            index++;
            JMenuItem item = new JMenuItem(entry.getKey());
            if (index <= 9) {
                item.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_0 + index, menuShortcut()));
            }
            item.addActionListener(e -> select(entry.getKey()));
            view.add(item);
        }
        if (user.role().has(Permission.VIEW_TODAY)) {
            view.addSeparator();
            JMenuItem focusMode = new JMenuItem("Focus mode");
            focusMode.addActionListener(e -> openFocusMode());
            view.add(focusMode);
        }
        return view;
    }

    private JMenu buildAccountMenu() {
        JMenu account = new JMenu("Account");
        account.setMnemonic(KeyEvent.VK_A);

        JMenuItem password = new JMenuItem("Change password…");
        password.addActionListener(e -> changePassword());
        account.add(password);
        account.addSeparator();

        JMenuItem signOut = new JMenuItem("Sign out");
        signOut.addActionListener(e -> {
            if (Ui.confirm(this, "Sign out and return to the sign-in screen?", "Sign out")) {
                logoutAction.run();
            }
        });
        account.add(signOut);
        return account;
    }

    private JMenu buildHelpMenu() {
        JMenu help = new JMenu("Help");
        help.setMnemonic(KeyEvent.VK_H);

        JMenuItem guide = new JMenuItem("User guide");
        guide.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0));
        guide.addActionListener(e -> HelpDialog.open(this));
        help.add(guide);

        JMenuItem connection = new JMenuItem("Check database connection");
        connection.addActionListener(e -> checkDatabase());
        help.add(connection);
        help.addSeparator();

        JMenuItem terms = new JMenuItem("Terms of use");
        terms.addActionListener(e -> LegalDialog.open(this, "Terms of use",
                "Version " + AppInfo.TERMS_VERSION + " · " + AppInfo.RELEASE,
                AppInfo.TERMS_TEXT));
        help.add(terms);

        JMenuItem privacy = new JMenuItem("Privacy notice");
        privacy.addActionListener(e -> LegalDialog.open(this, "Privacy notice",
                "Version " + AppInfo.TERMS_VERSION + " · " + AppInfo.RELEASE,
                AppInfo.PRIVACY_TEXT));
        help.add(privacy);
        help.addSeparator();

        JMenuItem about = new JMenuItem("About this application");
        about.addActionListener(e -> AboutDialog.open(this, services, user));
        help.add(about);
        return help;
    }

    private static int menuShortcut() {
        return Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
    }

    private void openFocusMode() {
        javax.swing.JFrame frame = new javax.swing.JFrame("Front Desk \u2014 Focus Mode");
        frame.setDefaultCloseOperation(javax.swing.JFrame.DISPOSE_ON_CLOSE);
        frame.add(new TodayPanel(services, user));
        frame.setExtendedState(javax.swing.JFrame.MAXIMIZED_BOTH);
        frame.setVisible(true);
    }

    private void refreshCurrent() {
        if (currentKey == null) {
            return;
        }
        JComponent component = cards.get(currentKey);
        if (component instanceof Refreshable refreshable) {
            refreshable.onShown();
        }
    }

    private void checkDatabase() {
        Async.runQuietly(() -> services.database().withConnection(connection ->
                AppInfo.databaseLabel(connection.getMetaData().getDatabaseProductName(),
                        connection.getMetaData().getDatabaseProductVersion())),
                status -> Ui.info(this, "Connected. " + status + " is answering normally."),
                error -> Ui.warn(this, "Database unavailable",
                        "The database did not answer. Check that MySQL is running, then try again."));
    }

    /** Same path as the window's close button, so Exit asks for confirmation too. */
    public void requestExit() {
        dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING));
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
