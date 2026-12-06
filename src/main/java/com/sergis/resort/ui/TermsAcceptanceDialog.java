package com.sergis.resort.ui;

import com.sergis.resort.model.User;
import com.sergis.resort.service.TermsService;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Window;

/**
 * Shown after sign-in when this account has not accepted the current terms version. It cannot
 * be dismissed into the console: the only outcomes are accepting, or signing out.
 */
public final class TermsAcceptanceDialog extends JDialog {

    private final User user;
    private final TermsService terms;
    private final JCheckBox acceptBox = new JCheckBox();
    private final JButton acceptButton = Ui.primary("Accept and continue");
    private boolean accepted;

    private TermsAcceptanceDialog(Window owner, User user, TermsService terms) {
        super(owner, "Terms of use", ModalityType.APPLICATION_MODAL);
        this.user = user;
        this.terms = terms;
        setIconImage(Brand.appIcon());
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        getContentPane().setBackground(Theme.SURFACE);
        setLayout(new BorderLayout());

        add(Ui.dialogHeader("Before you continue",
                user.fullName() + " · accept the terms that govern this console."),
                BorderLayout.NORTH);

        JTextArea document = new JTextArea(AppInfo.TERMS_TEXT);
        document.setEditable(false);
        document.setLineWrap(true);
        document.setWrapStyleWord(true);
        document.setFont(Theme.font(Font.PLAIN, 12));
        document.setForeground(Theme.TEXT);
        document.setBackground(Theme.SURFACE);
        document.setCaretPosition(0);
        document.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        JScrollPane scroll = new JScrollPane(document);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER_SOFT));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.setPreferredSize(new Dimension(720, 420));

        JPanel holder = new JPanel(new BorderLayout());
        holder.setOpaque(false);
        holder.setBorder(BorderFactory.createEmptyBorder(0, 22, 0, 22));
        holder.add(scroll, BorderLayout.CENTER);
        add(holder, BorderLayout.CENTER);

        acceptBox.setText("I have read and accept the Terms of Use (version "
                + AppInfo.TERMS_VERSION + ") and the Privacy Notice.");
        acceptBox.setFont(Theme.font(Font.PLAIN, 12));
        acceptBox.setForeground(Theme.TEXT);
        acceptBox.setOpaque(false);

        JButton privacy = new JButton("Read the privacy notice");
        privacy.addActionListener(e -> LegalDialog.open(this, "Privacy notice",
                "Version " + AppInfo.TERMS_VERSION + " · " + AppInfo.RELEASE,
                AppInfo.PRIVACY_TEXT));

        JPanel acceptRow = new JPanel(new BorderLayout());
        acceptRow.setOpaque(false);
        acceptRow.setBorder(BorderFactory.createEmptyBorder(12, 22, 0, 22));
        acceptRow.add(acceptBox, BorderLayout.CENTER);

        JButton signOut = new JButton("Sign out");
        signOut.addActionListener(e -> dispose());
        acceptButton.addActionListener(e -> accept());

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        JPanel footer = new JPanel(new BorderLayout());
        footer.setBackground(Theme.SURFACE);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.BORDER_SOFT),
                BorderFactory.createEmptyBorder(14, 22, 18, 22)));
        actions.add(signOut);
        actions.add(acceptButton);
        footer.add(privacy, BorderLayout.WEST);
        footer.add(actions, BorderLayout.EAST);

        // The acceptance row and the buttons share the same lower band.
        JPanel lower = new JPanel(new BorderLayout());
        lower.setOpaque(false);
        lower.add(acceptRow, BorderLayout.NORTH);
        lower.add(footer, BorderLayout.SOUTH);

        add(lower, BorderLayout.PAGE_END);
        getRootPane().setDefaultButton(acceptButton);
        Ui.installEscape(this);
        // Keep the gate fully on screen; 740px is taller than a 768p work area.
        Rectangle usable = GraphicsEnvironment.getLocalGraphicsEnvironment()
                .getMaximumWindowBounds();
        int width = Math.min(820, usable.width - 40);
        int height = Math.min(740, usable.height - 40);
        setSize(width, height);
        setMinimumSize(new Dimension(Math.min(660, width), Math.min(560, height)));
        setLocationRelativeTo(owner);
    }

    /** @return true only when the account accepted the current terms */
    public static boolean show(Window owner, User user, TermsService terms) {
        TermsAcceptanceDialog dialog = new TermsAcceptanceDialog(owner, user, terms);
        dialog.setVisible(true);
        return dialog.accepted;
    }

    private void accept() {
        if (!acceptBox.isSelected()) {
            Ui.warn(this, "Terms not accepted",
                    "Tick the box to confirm you accept the Terms of Use and the Privacy Notice.");
            return;
        }
        Async.run(acceptButton, () -> {
            terms.accept(user, AppInfo.TERMS_VERSION);
            return null;
        }, ignored -> {
            accepted = true;
            dispose();
        }, error -> Ui.warn(this, "Could not record acceptance",
                "The acceptance could not be saved. Ask an administrator to apply "
                        + "sql/V6__terms_acceptance.sql, then try again."));
    }

}
