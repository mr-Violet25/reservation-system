package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.Permission;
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

    public MainFrame(Services services, User user) {
        super("Sergi's Beach Resort and Hotel");
        this.services = services;
        this.user = user;

        JPanel header = buildHeader();

        JTabbedPane tabs = new JTabbedPane();
        if (user.role().has(Permission.VIEW_TODAY)) {
            tabs.addTab("Today", new TodayPanel(services, user));
        }
        if (user.role().has(Permission.VIEW_RESERVATIONS)) {
            tabs.addTab("Reservations", new ReservationsPanel(services, user));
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
        if (user.role().has(Permission.VIEW_REPORTS)) {
            tabs.addTab("Reports", new ReportsPanel(services, user));
        }
        if (user.role().has(Permission.MANAGE_USERS)) {
            tabs.addTab("Users", new UsersPanel(services, user));
        }
        if (user.role().has(Permission.VIEW_AUDIT_LOG)) {
            tabs.addTab("Audit log", new AuditPanel(services, user));
        }

        setLayout(new BorderLayout());
        add(header, BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(1020, 660));
        setSize(1220, 780);
        setLocationRelativeTo(null);
    }

    public void setLogoutAction(Runnable logoutAction) {
        this.logoutAction = logoutAction;
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));

        JLabel title = new JLabel("Sergi's Beach Resort and Hotel");
        title.setFont(title.getFont().deriveFont(Font.BOLD, title.getFont().getSize2D() + 4f));

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        JLabel who = new JLabel(user.fullName() + "  ·  " + user.role());
        JButton changePassword = new JButton("Change password");
        changePassword.addActionListener(e -> changePassword());
        JButton logout = new JButton("Log out");
        logout.addActionListener(e -> {
            if (Ui.confirm(this, "Log out and return to the sign-in screen?", "Log out")) {
                logoutAction.run();
            }
        });
        actions.add(who);
        actions.add(Box.createHorizontalStrut(8));
        actions.add(changePassword);
        actions.add(logout);

        header.add(title, BorderLayout.WEST);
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
