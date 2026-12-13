package com.sergis.resort.ui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Window;

/** The user guide from the Help menu: how the desk works, and every keyboard shortcut. */
public final class HelpDialog extends JDialog {

    private HelpDialog(Window owner) {
        super(owner, "User guide", ModalityType.APPLICATION_MODAL);
        setIconImage(Brand.appIcon());
        getContentPane().setBackground(Theme.SURFACE);
        setLayout(new BorderLayout());

        add(Ui.dialogHeader("User guide",
                AppInfo.EDITION + " · version " + AppInfo.VERSION), BorderLayout.NORTH);

        JTextArea text = new JTextArea(GUIDE);
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setFont(Theme.font(Font.PLAIN, 12));
        text.setForeground(Theme.TEXT);
        text.setBackground(Theme.SURFACE);
        text.setCaretPosition(0);
        text.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        JScrollPane scroll = new JScrollPane(text);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER_SOFT));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.setPreferredSize(new Dimension(700, 440));

        JPanel body = new JPanel(new BorderLayout());
        body.setOpaque(false);
        body.setBorder(BorderFactory.createEmptyBorder(0, 22, 0, 22));
        body.add(scroll, BorderLayout.CENTER);
        add(body, BorderLayout.CENTER);

        JButton close = Ui.primary("Close");
        close.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setOpaque(false);
        buttons.setBorder(BorderFactory.createEmptyBorder(14, 22, 18, 22));
        buttons.add(close);
        add(buttons, BorderLayout.SOUTH);

        getRootPane().setDefaultButton(close);
        Ui.installEscape(this);
        setSize(780, 700);
        setMinimumSize(new Dimension(620, 480));
        setLocationRelativeTo(owner);
    }

    public static void open(Component parent) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        new HelpDialog(owner).setVisible(true);
    }

    private static final String GUIDE = """
            SIGNING IN

            Use the staff account your manager created. There is no shared or default password.
            Five wrong passwords lock that username for five minutes. The console returns to the
            sign-in screen by itself after the idle period set in Settings, and the Help menu
            item "Sign out" ends your session immediately.

            Only the screens your role allows appear in the navigation rail. The number in a
            badge is work waiting there: arrivals, unverified online deposits, rooms that still
            need housekeeping, or guest messages. Opening that screen clears the badge.

            A DAY AT THE DESK

            1. Today shows arrivals, departures and guests in house, with the balance still owed
               on each. Housekeeping shows which rooms are clean and can be sold.
            2. Reservations holds every booking. Select a row to open the slip, take a payment,
               check a guest in or out, or cancel. Online bookings arrive here with the source
               "Online" and are refreshed every five seconds.
            3. Online deposits lists GCash, Maya and bank claims from the website, with any
               receipt photo. Accepting posts the payment to the ledger; refusing records the
               reason. A pending online booking needs at least 50% paid before it can be
               confirmed, and a transfer reference can be posted only once. Nothing touches the
               ledger until someone verifies it.
            4. Rooms holds the room list, maintenance blocks and seasonal rates. A blocked,
               dirty or out-of-order room is not offered for sale.
            5. Calendar is the fourteen-day picture of stays and blocks.
            6. Reports and the cash report are Manager tools; the CSV export opens in
               Excel with the peso sign and accents intact.
            7. Settings (Manager) holds tax, service charge, the online cancellation window, the
               front-desk discount limit, the idle lock-out, the calendar feed token and the date
               of the newest backup. Website content lives in the Website tab.

            KEYBOARD

            F1              Open this guide
            F5              Refresh the screen you are on
            Ctrl + 1 … 9    Jump to the numbered screen in the rail
            Ctrl + Q        Quit the console
            Esc             Close a dialog without saving
            Enter           Confirm the highlighted button

            WHERE THE DATA LIVES

            Everything is stored in the resort's MySQL database on this machine or the local
            network. No reservation data is sent to a cloud service. Application logs are kept in
            the logs folder; Help > About shows the exact path and can copy it for support.

            Keep daily database dumps, and keep a copy off this machine. A backup that exists
            only on the disk that fails is not a backup.

            HELP AND SUPPORT

            Front desk: %s · %s
            %s

            Before calling for help, open Help > About and use "Copy diagnostics": it gives the
            version, database status and log folder in one message.
            """.formatted(AppInfo.SUPPORT_PHONE, AppInfo.SUPPORT_EMAIL, AppInfo.ADDRESS);
}
