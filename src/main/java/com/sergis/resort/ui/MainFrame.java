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
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.Arrays;

/**
 * Main window. Tabs the signed-in user has no permission for are never created, and the
 * header always shows who is signed in.
 */
public final class MainFrame extends JFrame {

    private final Services services;
    private final User user;
    private Runnable logoutAction = () -> {
    };
    private ReservationsPanel reservationsPanel;
    private ChatPanel chatPanel;
    private StaffChatPanel staffChatPanel;
    private BadgeTab reservationsTab;
    private BadgeTab chatTab;
    private OnlinePoller poller;

    public MainFrame(Services services, User user) {
        super("Sergi's Beach Resort and Hotel");
        this.services = services;
        this.user = user;
        setIconImage(Brand.appIcon());

        JPanel header = buildHeader();

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(Theme.font(Font.PLAIN, 13));
        tabs.setBorder(BorderFactory.createEmptyBorder(6, 10, 0, 10));
        tabs.setBackground(Theme.SURFACE);
        if (user.role().has(Permission.VIEW_TODAY)) {
            tabs.addTab("Today", new TodayPanel(services, user));
        }
        if (user.role().has(Permission.VIEW_RESERVATIONS)) {
            reservationsPanel = new ReservationsPanel(services, user);
            reservationsTab = addBadgeTab(tabs, "Reservations", reservationsPanel);
        }
        if (user.role() == Role.FRONT_DESK || user.role() == Role.MANAGER) {
            chatPanel = new ChatPanel(services, user);
            chatTab = addBadgeTab(tabs, "Chat", chatPanel);
        }
        if (user.role() == Role.FRONT_DESK || user.role() == Role.MANAGER) {
            staffChatPanel = new StaffChatPanel(services, user);
            tabs.addTab("Staff chat", staffChatPanel);
        }
        if (user.role().has(Permission.VIEW_CALENDAR)) {
            tabs.addTab("Calendar", new CalendarPanel(services, user));
        }
        if (user.role().has(Permission.VIEW_GUESTS)) {
            tabs.addTab("Guests", new GuestsPanel(services, user));
        }
        if (user.role().has(Permission.VIEW_ROOMS)) {
            tabs.addTab("Rooms", new RoomsPanel(services, user));
        }
        if (user.role().has(Permission.MANAGE_WEBSITE)) {
            tabs.addTab("Website", new WebsitePanel(services, user));
        }
        if (user.role().has(Permission.VIEW_REPORTS)) {
            tabs.addTab("Reports", new ReportsPanel(services, user));
        }
        if (user.role().has(Permission.MANAGE_USERS)) {
            tabs.addTab("Users", new UsersPanel(services, user));
        }
        if (user.role().has(Permission.VIEW_AUDIT_LOG)) {
            tabs.addTab("Audit log", new AuditPanel(services, user));
        }
        tabs.addChangeListener(e -> {
            if (tabs.getSelectedComponent() instanceof Refreshable refreshable) {
                refreshable.onShown();
            }
            // Opening the tab counts as reading its activity.
            if (reservationsTab != null && tabs.getSelectedComponent() == reservationsPanel) {
                reservationsTab.clear();
            }
            if (chatTab != null && tabs.getSelectedComponent() == chatPanel) {
                chatTab.clear();
            }
            if (reservationsTab != null) {
                reservationsTab.setActive(tabs.getSelectedComponent() == reservationsPanel);
            }
            if (chatTab != null) {
                chatTab.setActive(tabs.getSelectedComponent() == chatPanel);
            }
        });
        tabs.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                clearTabBadge(tabs, e);
            }
        });

        // Background poller: watches shared MySQL for new online reservations and waiting
        // chat conversations, then nudges the relevant panels to refresh.
        if (reservationsPanel != null || chatPanel != null) {
            poller = new OnlinePoller(services, user,
                    reservationsPanel != null ? () -> SwingUtilities.invokeLater(() -> {
                        reservationsPanel.refresh();
                        notifyTab(reservationsTab);
                    }) : null,
                    chatPanel != null ? () -> SwingUtilities.invokeLater(() -> {
                        chatPanel.refresh();
                        notifyTab(chatTab);
                    }) : null);
            poller.start();
        }

        setLayout(new BorderLayout());
        add(header, BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(1020, 660));
        setSize(1220, 780);
        setLocationRelativeTo(null);
        // Start with focus on the tabs, not on the header's Change password button,
        // which would otherwise show a focus ring as soon as the window opens.
        SwingUtilities.invokeLater(tabs::requestFocusInWindow);
    }

    public void setLogoutAction(Runnable logoutAction) {
        this.logoutAction = logoutAction;
    }

    private static BadgeTab addBadgeTab(JTabbedPane tabs, String title, java.awt.Component content) {
        BadgeTab tab = new BadgeTab(title);
        tabs.addTab(null, content);
        tabs.setTabComponentAt(tabs.getTabCount() - 1, tab);
        return tab;
    }

    /** Shows the tab's unread dot; opening or clicking the tab clears it. */
    private static void notifyTab(BadgeTab tab) {
        if (tab != null) {
            tab.markUnread();
        }
    }

    /** A click dismisses the dot even when the tab was already the selected one. */
    private void clearTabBadge(JTabbedPane tabs, java.awt.event.MouseEvent event) {
        int index = tabs.indexAtLocation(event.getX(), event.getY());
        if (index < 0) {
            return;
        }
        java.awt.Component content = tabs.getComponentAt(index);
        if (reservationsTab != null && content == reservationsPanel) {
            reservationsTab.clear();
        }
        if (chatTab != null && content == chatPanel) {
            chatTab.clear();
        }
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setBackground(Theme.SURFACE);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER),
                BorderFactory.createEmptyBorder(12, 20, 12, 20)));

        JPanel mark = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        mark.setOpaque(true);
        mark.setBackground(new Color(0xF5, 0xF1, 0xEC));
        mark.setPreferredSize(new Dimension(42, 42));
        mark.putClientProperty("JComponent.roundRect", true);
        mark.add(new JLabel(Brand.mark(34)));

        JPanel brandText = new JPanel();
        brandText.setLayout(new BoxLayout(brandText, BoxLayout.Y_AXIS));
        brandText.setOpaque(false);
        JLabel name = new JLabel("Sergi's Beach Resort");
        name.setFont(Theme.font(Font.BOLD, 17));
        name.setForeground(Theme.TEXT);
        JLabel tagline = new JLabel("Reservation system");
        tagline.setFont(Theme.font(Font.PLAIN, 11));
        tagline.setForeground(Theme.MUTED);
        brandText.add(name);
        brandText.add(Box.createVerticalStrut(2));
        brandText.add(tagline);

        JPanel brand = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        brand.setOpaque(false);
        brand.add(mark);
        brand.add(brandText);

        JLabel who = new JLabel(user.fullName(), JLabel.RIGHT);
        who.setFont(Theme.font(Font.BOLD, 13));
        JLabel role = new JLabel(UserDialog.roleLabel(user.role()).toUpperCase(java.util.Locale.ROOT));
        role.setFont(Theme.font(Font.BOLD, 10));
        role.setForeground(Theme.ACCENT);
        role.setOpaque(true);
        role.setBackground(Theme.ACCENT_SOFT);
        role.setBorder(BorderFactory.createEmptyBorder(2, 8, 2, 8));
        role.putClientProperty("JComponent.roundRect", true);

        JPanel identity = new JPanel();
        identity.setLayout(new BoxLayout(identity, BoxLayout.Y_AXIS));
        identity.setOpaque(false);
        who.setAlignmentX(JLabel.RIGHT_ALIGNMENT);
        role.setAlignmentX(JLabel.RIGHT_ALIGNMENT);
        identity.add(who);
        identity.add(Box.createVerticalStrut(3));
        identity.add(role);

        JButton changePassword = new JButton("Change password");
        changePassword.addActionListener(e -> changePassword());
        JButton logout = new JButton("Log out");
        logout.addActionListener(e -> {
            if (Ui.confirm(this, "Log out and return to the sign-in screen?", "Log out")) {
                logoutAction.run();
            }
        });

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        actions.setOpaque(false);
        actions.add(identity);
        actions.add(Box.createHorizontalStrut(4));
        actions.add(changePassword);
        actions.add(logout);

        header.add(brand, BorderLayout.WEST);
        header.add(actions, BorderLayout.EAST);
        return header;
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
        if (!Arrays.equals(next.getPassword(), confirm.getPassword())) {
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
