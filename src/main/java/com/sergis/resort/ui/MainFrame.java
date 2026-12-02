package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.Permission;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JComponent;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Main window. A left sidebar drives a card-based content area; tabs the signed-in user
 * has no permission for are never created, and the sidebar always shows who is signed in.
 */
public final class MainFrame extends JFrame {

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
    private final Map<String, JButton> navButtons = new LinkedHashMap<>();
    private final Map<String, JLabel> navBadges = new LinkedHashMap<>();
    private String currentKey;

    public MainFrame(Services services, User user) {
        super("Sergi's Beach Resort and Hotel");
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
        content.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));

        // Register cards in display order.
        addCard("Today", "Today", () -> new TodayPanel(services, user), user.role().has(Permission.VIEW_TODAY));
        addCard("Reservations", "Reservations", () -> reservationsPanel, reservationsPanel != null);
        addCard("Chat", "Chat", () -> chatPanel, chatPanel != null);
        addCard("Staff chat", "Staff chat", () -> staffChatPanel, staffChatPanel != null);
        addCard("Calendar", "Calendar", () -> new CalendarPanel(services, user), user.role().has(Permission.VIEW_CALENDAR));
        addCard("Guests", "Guests", () -> new GuestsPanel(services, user), user.role().has(Permission.VIEW_GUESTS));
        addCard("Rooms", "Rooms", () -> new RoomsPanel(services, user), user.role().has(Permission.VIEW_ROOMS));
        addCard("Website", "Website", () -> new WebsitePanel(services, user), user.role().has(Permission.MANAGE_WEBSITE));
        addCard("Reports", "Reports", () -> new ReportsPanel(services, user), user.role().has(Permission.VIEW_REPORTS));
        addCard("Users", "Users", () -> new UsersPanel(services, user), user.role().has(Permission.MANAGE_USERS));
        addCard("Audit log", "Audit log", () -> new AuditPanel(services, user), user.role().has(Permission.VIEW_AUDIT_LOG));

        // Select the first available tab.
        if (!cards.isEmpty()) {
            select(cards.keySet().iterator().next());
        }

        JPanel sidebar = buildSidebar();
        JPanel shell = new JPanel(new BorderLayout());
        shell.setBackground(Theme.CANVAS);
        shell.add(sidebar, BorderLayout.WEST);
        shell.add(content, BorderLayout.CENTER);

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

        setLayout(new BorderLayout());
        add(shell, BorderLayout.CENTER);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(1180, 720));
        setSize(1320, 820);
        setLocationRelativeTo(null);
    }

    private void addCard(String key, String label, java.util.function.Supplier<JComponent> factory, boolean allowed) {
        if (!allowed) {
            return;
        }
        JComponent component = factory.get();
        if (component == null) {
            return;
        }
        cards.put(key, component);
        content.add(component, key);

        // Nav row.
        JPanel row = new JPanel(new BorderLayout());
        row.setOpaque(false);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));

        JButton button = new JButton(label);
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setFont(Theme.font(Font.PLAIN, 13));
        button.setForeground(Theme.SIDEBAR_TEXT);
        button.setBackground(Theme.SIDEBAR_BG);
        button.setBorder(BorderFactory.createEmptyBorder(10, 20, 10, 12));
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setOpaque(true);
        button.setContentAreaFilled(true);
        button.addActionListener(e -> select(key));
        styleNavButton(button, false);
        button.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                if (!key.equals(currentKey)) {
                    button.setBackground(Theme.SIDEBAR_HOVER);
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                if (!key.equals(currentKey)) {
                    button.setBackground(Theme.SIDEBAR_BG);
                }
            }
        });
        navButtons.put(key, button);
        row.add(button, BorderLayout.CENTER);

        JLabel badge = new JLabel();
        badge.setFont(Theme.font(Font.BOLD, 10));
        badge.setForeground(Color.WHITE);
        badge.setBackground(Theme.DANGER);
        badge.setOpaque(true);
        badge.setBorder(BorderFactory.createEmptyBorder(2, 7, 2, 7));
        badge.setVisible(false);
        JPanel badgeWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        badgeWrap.setOpaque(false);
        badgeWrap.add(badge);
        row.add(badgeWrap, BorderLayout.EAST);
        navBadges.put(key, badge);

        // Insert into sidebar's nav list (handled in buildSidebar via a shared panel).
    }

    // Sidebar is built after cards are registered, so we need a two-pass approach. Instead
    // we build the sidebar lazily here by collecting rows. To keep it simple, rebuild:
    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setPreferredSize(new Dimension(232, 0));
        sidebar.setBackground(Theme.SIDEBAR_BG);

        // Brand block.
        JPanel brand = new JPanel();
        brand.setLayout(new BoxLayout(brand, BoxLayout.Y_AXIS));
        brand.setOpaque(false);
        brand.setBorder(BorderFactory.createEmptyBorder(22, 20, 18, 20));
        JLabel mark = new JLabel(Brand.mark(30));
        mark.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel name = new JLabel("Sergi's Beach Resort");
        name.setFont(Theme.font(Font.BOLD, 15));
        name.setForeground(Theme.SIDEBAR_TEXT);
        name.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel tag = new JLabel("Reservation system");
        tag.setFont(Theme.font(Font.PLAIN, 11));
        tag.setForeground(Theme.SIDEBAR_MUTED);
        tag.setAlignmentX(Component.LEFT_ALIGNMENT);
        brand.add(mark);
        brand.add(Box.createVerticalStrut(10));
        brand.add(name);
        brand.add(Box.createVerticalStrut(2));
        brand.add(tag);
        sidebar.add(brand, BorderLayout.NORTH);

        // Nav list. Reconstruct from navButtons order.
        JPanel nav = new JPanel();
        nav.setLayout(new BoxLayout(nav, BoxLayout.Y_AXIS));
        nav.setOpaque(false);
        nav.setBorder(BorderFactory.createEmptyBorder(8, 0, 8, 0));
        for (String key : navButtons.keySet()) {
            JPanel row = new JPanel(new BorderLayout());
            row.setOpaque(false);
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
            row.add(navButtons.get(key), BorderLayout.CENTER);
            JLabel badge = navBadges.get(key);
            if (badge != null) {
                JPanel badgeWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
                badgeWrap.setOpaque(false);
                badgeWrap.add(badge);
                row.add(badgeWrap, BorderLayout.EAST);
            }
            nav.add(row);
            nav.add(Box.createVerticalStrut(2));
        }
        // Wrap nav in scroll just in case.
        javax.swing.JScrollPane scroll = new javax.swing.JScrollPane(nav);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setHorizontalScrollBarPolicy(javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sidebar.add(scroll, BorderLayout.CENTER);

        // Footer: identity + actions.
        JPanel footer = new JPanel();
        footer.setLayout(new BoxLayout(footer, BoxLayout.Y_AXIS));
        footer.setOpaque(false);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(0x33, 0x41, 0x55)),
                BorderFactory.createEmptyBorder(14, 20, 18, 20)));

        JLabel who = new JLabel(user.fullName());
        who.setFont(Theme.font(Font.BOLD, 13));
        who.setForeground(Theme.SIDEBAR_TEXT);
        who.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel role = new JLabel(UserDialog.roleLabel(user.role()).toUpperCase(java.util.Locale.ROOT));
        role.setFont(Theme.font(Font.BOLD, 10));
        role.setForeground(Theme.ACCENT);
        role.setAlignmentX(Component.LEFT_ALIGNMENT);
        footer.add(who);
        footer.add(Box.createVerticalStrut(2));
        footer.add(role);
        footer.add(Box.createVerticalStrut(12));

        JButton changePassword = new JButton("Change password");
        styleFooterButton(changePassword);
        changePassword.addActionListener(e -> changePassword());
        JButton logout = new JButton("Log out");
        styleFooterButton(logout);
        logout.addActionListener(e -> {
            if (Ui.confirm(this, "Log out and return to the sign-in screen?", "Log out")) {
                logoutAction.run();
            }
        });
        footer.add(changePassword);
        footer.add(Box.createVerticalStrut(6));
        footer.add(logout);
        sidebar.add(footer, BorderLayout.SOUTH);

        return sidebar;
    }

    private void styleNavButton(JButton button, boolean active) {
        if (active) {
            button.setBackground(Theme.SIDEBAR_ACTIVE);
            button.setForeground(Color.WHITE);
            button.setFont(Theme.font(Font.BOLD, 13));
            button.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 3, 0, 0, Theme.ACCENT),
                    BorderFactory.createEmptyBorder(10, 17, 10, 12)));
        } else {
            button.setBackground(Theme.SIDEBAR_BG);
            button.setForeground(Theme.SIDEBAR_TEXT);
            button.setFont(Theme.font(Font.PLAIN, 13));
            button.setBorder(BorderFactory.createEmptyBorder(10, 20, 10, 12));
        }
    }

    private void styleFooterButton(JButton button) {
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setFont(Theme.font(Font.PLAIN, 12));
        button.setForeground(Theme.SIDEBAR_TEXT);
        button.setBackground(new Color(0x33, 0x41, 0x55));
        button.setBorder(BorderFactory.createEmptyBorder(7, 12, 7, 12));
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setOpaque(true);
        button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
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
            styleNavButton(navButtons.get(currentKey), false);
            navButtons.get(currentKey).setBackground(Theme.SIDEBAR_BG);
        }
        currentKey = key;
        styleNavButton(navButtons.get(key), true);
        cardLayout.show(content, key);

        // Clear unread badge.
        JLabel badge = navBadges.get(key);
        if (badge != null) {
            badge.setVisible(false);
        }

        JComponent c = cards.get(key);
        if (c instanceof Refreshable refreshable) {
            refreshable.onShown();
        }
    }

    private void markUnread(String key) {
        if (key.equals(currentKey)) {
            return;
        }
        JLabel badge = navBadges.get(key);
        if (badge != null) {
            badge.setText("New");
            badge.setVisible(true);
        }
    }

    private void changePassword() {
        JPasswordField current = new JPasswordField(16);
        JPasswordField next = new JPasswordField(16);
        JPasswordField confirm = new JPasswordField(16);
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.add(new JLabel("Current password"));
        panel.add(current);
        panel.add(Box.createVerticalStrut(6));
        panel.add(new JLabel("New password (at least 8 characters)"));
        panel.add(next);
        panel.add(Box.createVerticalStrut(6));
        panel.add(new JLabel("Confirm new password"));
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
