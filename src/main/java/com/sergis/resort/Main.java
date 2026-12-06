package com.sergis.resort;

import com.formdev.flatlaf.FlatLightLaf;
import com.sergis.resort.model.User;
import com.sergis.resort.repo.Database;
import com.sergis.resort.ui.AppInfo;
import com.sergis.resort.ui.FirstRunSetupDialog;
import com.sergis.resort.ui.LoginDialog;
import com.sergis.resort.ui.MainFrame;
import com.sergis.resort.ui.Splash;
import com.sergis.resort.ui.TermsAcceptanceDialog;
import com.sergis.resort.ui.Ui;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.lang.reflect.InvocationTargetException;
import java.time.Clock;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Starts the desktop application: logging, look and feel, a splash while the database pool
 * opens, first-run setup, login, and the main window. A log out disposes the window and returns
 * to the login screen without tearing down the connection pool.
 */
public final class Main {

    private static final Logger LOG = Logger.getLogger(Main.class.getName());

    private Main() {
    }

    public static void main(String[] args) {
        Logging.install();
        prepareUi();

        // The pool opens on this thread so the splash can paint and say what it is waiting for.
        Splash splash = Splash.show("Connecting to the reservation database…");

        final Services services;
        try {
            Database database = new Database();
            services = Services.wire(database, Clock.systemDefaultZone());
        } catch (RuntimeException e) {
            if (splash != null) {
                splash.close();
            }
            SwingUtilities.invokeLater(() -> Ui.showStartupError(e));
            return;
        }

        if (splash != null) {
            splash.message("Opening the sign-in screen…");
            splash.close();
        }
        SwingUtilities.invokeLater(() -> startSession(services));
    }

    static void startSession(Services services) {
        if (services.auth().isFirstRun()
                && !FirstRunSetupDialog.show(null, services)) {
            quit(services);
            return;
        }

        User user = LoginDialog.show(null, services.auth());
        if (user == null) {
            quit(services);
            return;
        }

        // Terms are accepted per account, so a new or promoted user sees this once per
        // version even though the first administrator accepted them during setup.
        boolean termsAccepted;
        try {
            termsAccepted = services.terms().hasAccepted(user, AppInfo.TERMS_VERSION);
        } catch (RuntimeException e) {
            LOG.log(Level.SEVERE, "Could not read the terms acceptance record", e);
            Ui.warn(null, "Database schema out of date",
                    "The terms acceptance table is missing. Run sql\\V6__terms_acceptance.sql "
                            + "as a MySQL administrator, then start the console again.");
            quit(services);
            return;
        }
        if (!termsAccepted && !TermsAcceptanceDialog.show(null, user, services.terms())) {
            SwingUtilities.invokeLater(() -> startSession(services));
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

    /** FlatLaf and the shared theme must be in place before any component is created. */
    private static void prepareUi() {
        try {
            SwingUtilities.invokeAndWait(() -> {
                installLookAndFeel();
                com.sergis.resort.ui.Theme.install();
            });
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (InvocationTargetException e) {
            LOG.log(Level.SEVERE, "Could not prepare the user interface",
                    e.getCause() == null ? e : e.getCause());
        }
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
