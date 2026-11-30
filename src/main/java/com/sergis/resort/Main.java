package com.sergis.resort;

import com.formdev.flatlaf.FlatLightLaf;
import com.sergis.resort.model.User;
import com.sergis.resort.repo.Database;
import com.sergis.resort.ui.FirstRunSetupDialog;
import com.sergis.resort.ui.LoginDialog;
import com.sergis.resort.ui.MainFrame;
import com.sergis.resort.ui.Ui;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.Clock;

/**
 * Starts the desktop application: logging, look and feel, database pool, first-run setup,
 * login, and the main window. A log out disposes the window and returns to the login screen
 * without tearing down the connection pool.
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        Logging.install();
        SwingUtilities.invokeLater(() -> {
            installLookAndFeel();
            com.sergis.resort.ui.Theme.install();
            Database database;
            try {
                database = new Database();
            } catch (RuntimeException e) {
                Ui.showStartupError(e);
                return;
            }
            startSession(Services.wire(database, Clock.systemDefaultZone()));
        });
    }

    static void startSession(Services services) {
        if (services.auth().isFirstRun() && !FirstRunSetupDialog.show(null, services.auth())) {
            quit(services);
            return;
        }

        User user = LoginDialog.show(null, services.auth());
        if (user == null) {
            quit(services);
            return;
        }

        MainFrame frame = new MainFrame(services, user);
        frame.setLogoutAction(() -> {
            frame.dispose();
            SwingUtilities.invokeLater(() -> startSession(services));
        });
        frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (Ui.confirm(frame, "Close the reservation system?", "Quit")) {
                    frame.dispose();
                    quit(services);
                }
            }
        });
        frame.setVisible(true);
    }

    private static void quit(Services services) {
        services.database().close();
        System.exit(0);
    }

    private static void installLookAndFeel() {
        try {
            FlatLightLaf.setup();
        } catch (Throwable flatLafFailed) {
            // FlatLaf is packaged with the app; fall back rather than refuse to start.
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // The cross-platform look and feel is always available.
            }
            java.util.logging.Logger.getLogger(Main.class.getName())
                    .log(java.util.logging.Level.WARNING, "FlatLaf unavailable, using the system look and feel",
                            flatLafFailed);
        }
        JFrame.setDefaultLookAndFeelDecorated(true);
    }
}
