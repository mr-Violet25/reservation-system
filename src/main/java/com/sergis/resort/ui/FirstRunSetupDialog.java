package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.security.PasswordPolicy;
import com.sergis.resort.service.AuthService;
import com.sergis.resort.service.TermsService;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.util.Arrays;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * First-run setup wizard. Shown only while the users table is empty: it confirms the database
 * connection, creates the first administrator and records acceptance of the terms of use.
 * There is no default account anywhere, so this is the one way in.
 */
public final class FirstRunSetupDialog extends JDialog {

    private static final Logger LOG = Logger.getLogger(FirstRunSetupDialog.class.getName());

    private static final int STEP_WELCOME = 0;
    private static final int STEP_ACCOUNT = 1;
    private static final int STEP_TERMS = 2;
    private static final int STEP_COUNT = 3;

    private final AuthService auth;
    private final TermsService terms;

    private final CardLayout cards = new CardLayout();
    private final JPanel cardPanel = new JPanel(cards);
    private final JLabel stepLabel = new JLabel();
    private final JButton backButton = new JButton("Back");
    private final JButton nextButton = Ui.primary("Continue");

    private final JTextField usernameField = new JTextField(22);
    private final JTextField fullNameField = new JTextField(22);
    private final JPasswordField passwordField = new JPasswordField(22);
    private final JPasswordField confirmField = new JPasswordField(22);
    private final JCheckBox acceptBox = new JCheckBox();

    private int step;
    private boolean created;

    private FirstRunSetupDialog(Window owner, AuthService auth, TermsService terms) {
        super(owner, "Set up " + AppInfo.PRODUCT, ModalityType.APPLICATION_MODAL);
        this.auth = auth;
        this.terms = terms;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setIconImage(Brand.appIcon());
        getContentPane().setBackground(Theme.SURFACE);
        setLayout(new BorderLayout());

        add(buildHeader(), BorderLayout.NORTH);
        add(buildBody(), BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);

        showStep(STEP_WELCOME);
        setResizable(false);
        pack();
        setMinimumSize(new Dimension(780, 640));
        setLocationRelativeTo(owner);
    }

    /** @return true when the administrator was created */
    public static boolean show(Component parent, Services services) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        FirstRunSetupDialog dialog = new FirstRunSetupDialog(owner,
                services.auth(), services.terms());
        dialog.setVisible(true);
        return dialog.created;
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(14, 0));
        header.setBackground(Theme.SURFACE);
        header.setBorder(BorderFactory.createEmptyBorder(24, 26, 16, 26));

        JLabel mark = new JLabel(Brand.mark(38));
        mark.setAlignmentY(Component.TOP_ALIGNMENT);

        JPanel text = new JPanel();
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.setOpaque(false);
        JLabel overline = new JLabel("FIRST-TIME SETUP");
        overline.setFont(Theme.font(Font.BOLD, 9));
        overline.setForeground(Theme.ACCENT);
        overline.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel title = new JLabel("Set up the console");
        title.setFont(Theme.display(Font.PLAIN, 25));
        title.setForeground(Theme.TEXT);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel subtitle = new JLabel("Three short steps, then the sign-in screen.");
        subtitle.setFont(Theme.font(Font.PLAIN, 12));
        subtitle.setForeground(Theme.MUTED);
        subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);

        text.add(overline);
        text.add(Box.createVerticalStrut(6));
        text.add(title);
        text.add(Box.createVerticalStrut(6));
        text.add(subtitle);

        stepLabel.setFont(Theme.mono(Font.BOLD, 10));
        stepLabel.setForeground(Theme.MUTED);
        stepLabel.setHorizontalAlignment(SwingConstants.RIGHT);
        stepLabel.setVerticalAlignment(SwingConstants.TOP);

        header.add(mark, BorderLayout.WEST);
        header.add(text, BorderLayout.CENTER);
        header.add(stepLabel, BorderLayout.EAST);
        return header;
    }

    private JPanel buildBody() {
        cardPanel.setBackground(Theme.SURFACE);
        cardPanel.setBorder(BorderFactory.createEmptyBorder(0, 26, 0, 26));
        cardPanel.add(welcomeStep(), String.valueOf(STEP_WELCOME));
        cardPanel.add(accountStep(), String.valueOf(STEP_ACCOUNT));
        cardPanel.add(termsStep(), String.valueOf(STEP_TERMS));

        JPanel body = new JPanel(new BorderLayout());
        body.setBackground(Theme.SURFACE);
        body.add(cardPanel, BorderLayout.CENTER);
        return body;
    }

    private JPanel welcomeStep() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);

        panel.add(paragraph("This wizard runs once, on the first launch. It confirms the database "
                + "connection, creates the first administrator, and records your acceptance of "
                + "the terms that govern the console."));
        panel.add(Box.createVerticalStrut(22));
        panel.add(checkpoint("01", "Database connection",
                "MySQL answered when the console started, so bookings and guests are reachable."));
        panel.add(Box.createVerticalStrut(14));
        panel.add(checkpoint("02", "Administrator account",
                "A named account with every permission. There is no default or shared password."));
        panel.add(Box.createVerticalStrut(14));
        panel.add(checkpoint("03", "Terms of use",
                "The licence and the privacy notice are shown and accepted in the last step."));
        panel.add(Box.createVerticalStrut(24));
        panel.add(mutedParagraph("Managers and front-desk accounts are added later from the "
                + "Users screen. Every account, sign-in and change is written to the audit "
                + "trail."));
        return panel;
    }

    private JPanel accountStep() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);

        panel.add(paragraph("This account holds every permission, so use a real password you "
                + "will remember. It is stored only as a bcrypt hash, never in readable form."));
        panel.add(Box.createVerticalStrut(18));

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        form.setAlignmentX(Component.LEFT_ALIGNMENT);
        int row = 0;
        row = addRow(form, row, "Username", usernameField,
                "Up to 50 characters; used to sign in.");
        row = addRow(form, row, "Full name", fullNameField,
                "Shown on the rail and in the audit trail.");
        row = addRow(form, row, "Password", passwordField,
                "At least " + PasswordPolicy.MIN_LENGTH + " characters.");
        addRow(form, row, "Confirm password", confirmField,
                "Type the same password again.");
        // A weighted empty column keeps the rows against the left edge instead of
        // letting GridBag centre the whole form in the wider card.
        GridBagConstraints filler = new GridBagConstraints();
        filler.gridx = 2;
        filler.gridy = 0;
        filler.weightx = 1;
        filler.fill = GridBagConstraints.HORIZONTAL;
        form.add(Box.createHorizontalStrut(1), filler);
        panel.add(form);

        panel.add(Box.createVerticalStrut(10));
        panel.add(mutedParagraph("If this password is lost, another administrator must reset the "
                + "account from the Users screen."));
        return panel;
    }

    private JPanel termsStep() {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);

        panel.add(paragraph("Read the terms below, then tick the box. They cover the licence for "
                + "this console and how guest data is handled."), BorderLayout.NORTH);

        JTextArea document = new JTextArea(AppInfo.TERMS_TEXT);
        document.setEditable(false);
        document.setLineWrap(true);
        document.setWrapStyleWord(true);
        document.setFont(Theme.font(Font.PLAIN, 11));
        document.setForeground(Theme.TEXT);
        document.setBackground(Theme.SURFACE);
        document.setCaretPosition(0);
        document.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        JScrollPane scroll = new JScrollPane(document);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER_SOFT));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.setPreferredSize(new Dimension(680, 292));
        panel.add(scroll, BorderLayout.CENTER);

        acceptBox.setText("I have read and accept the Terms of Use (version "
                + AppInfo.TERMS_VERSION + ") and the Privacy Notice.");
        acceptBox.setFont(Theme.font(Font.PLAIN, 12));
        acceptBox.setForeground(Theme.TEXT);
        acceptBox.setOpaque(false);

        JButton privacy = new JButton("Read the privacy notice");
        privacy.addActionListener(e -> LegalDialog.open(this, "Privacy notice",
                "Version " + AppInfo.TERMS_VERSION + " · " + AppInfo.RELEASE,
                AppInfo.PRIVACY_TEXT));

        JPanel acceptRow = new JPanel(new BorderLayout(12, 0));
        acceptRow.setOpaque(false);
        acceptRow.setBorder(BorderFactory.createEmptyBorder(2, 0, 0, 0));
        acceptRow.add(acceptBox, BorderLayout.CENTER);
        acceptRow.add(privacy, BorderLayout.EAST);
        panel.add(acceptRow, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildFooter() {
        JButton quit = new JButton("Quit setup");
        quit.addActionListener(e -> {
            if (Ui.confirm(this, "Close setup? The console cannot be opened until the first "
                    + "administrator exists.", "Quit setup")) {
                dispose();
            }
        });
        backButton.addActionListener(e -> showStep(step - 1));
        nextButton.addActionListener(e -> next());

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(backButton);
        actions.add(nextButton);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setBackground(Theme.SURFACE);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.BORDER_SOFT),
                BorderFactory.createEmptyBorder(14, 26, 18, 26)));
        footer.add(quit, BorderLayout.WEST);
        footer.add(actions, BorderLayout.EAST);
        return footer;
    }

    private void showStep(int index) {
        step = Math.max(STEP_WELCOME, Math.min(STEP_TERMS, index));
        cards.show(cardPanel, String.valueOf(step));
        stepLabel.setText("STEP " + (step + 1) + " OF " + STEP_COUNT);
        backButton.setEnabled(step > STEP_WELCOME);
        nextButton.setText(step == STEP_TERMS ? "Finish setup" : "Continue");
        if (step == STEP_ACCOUNT) {
            SwingUtilities.invokeLater(usernameField::requestFocusInWindow);
        } else {
            // Keep the focus ring off "Quit setup", which is the first control in the tab order.
            SwingUtilities.invokeLater(nextButton::requestFocusInWindow);
        }
        getRootPane().setDefaultButton(nextButton);
    }

    private void next() {
        switch (step) {
            case STEP_WELCOME -> showStep(STEP_ACCOUNT);
            case STEP_ACCOUNT -> {
                if (validateAccount()) {
                    showStep(STEP_TERMS);
                }
            }
            default -> finish();
        }
    }

    private boolean validateAccount() {
        String username = usernameField.getText().trim();
        String fullName = fullNameField.getText().trim();
        char[] password = passwordField.getPassword();
        char[] confirm = confirmField.getPassword();

        if (username.isEmpty() || fullName.isEmpty() || password.length == 0
                || confirm.length == 0) {
            Ui.warn(this, "Missing details", "Fill in every field before continuing.");
            return false;
        }
        if (password.length < PasswordPolicy.MIN_LENGTH) {
            Ui.warn(this, "Password too short",
                    "The password must be at least " + PasswordPolicy.MIN_LENGTH
                            + " characters long.");
            return false;
        }
        if (!Arrays.equals(password, confirm)) {
            Ui.warn(this, "Passwords do not match", "Type the same password in both fields.");
            return false;
        }
        return true;
    }

    private void finish() {
        if (!acceptBox.isSelected()) {
            Ui.warn(this, "Terms not accepted",
                    "Tick the box confirming you accept the Terms of Use and the Privacy Notice.");
            return;
        }
        if (!validateAccount()) {
            showStep(STEP_ACCOUNT);
            return;
        }

        String username = usernameField.getText().trim();
        String fullName = fullNameField.getText().trim();
        char[] secret = passwordField.getPassword();
        String password = new String(secret);
        Arrays.fill(secret, '\0');

        Async.run(nextButton, () -> auth.createFirstAdmin(username, fullName, password), admin -> {
            recordAcceptance(admin);
            created = true;
            Ui.info(this, "Administrator " + admin.username()
                    + " is ready. Sign in with the password you just chose.");
            dispose();
        });
    }

    /**
     * Records the first administrator's own acceptance; a failure here must not lose the
     * account that was just created, so it is logged and the sign-in gate covers it later.
     */
    private void recordAcceptance(com.sergis.resort.model.User admin) {
        try {
            terms.accept(admin, AppInfo.TERMS_VERSION);
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Could not record terms acceptance", e);
        }
    }

    private static JPanel checkpoint(String index, String title, String detail) {
        JPanel row = new JPanel();
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel number = new JLabel(index);
        number.setFont(Theme.display(Font.PLAIN, 13));
        number.setForeground(Theme.ACCENT);
        number.setPreferredSize(new Dimension(30, 20));
        number.setMaximumSize(new Dimension(30, 20));
        number.setVerticalAlignment(SwingConstants.TOP);

        JPanel text = new JPanel();
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.setOpaque(false);
        JLabel heading = new JLabel(title);
        heading.setFont(Theme.font(Font.BOLD, 13));
        heading.setForeground(Theme.TEXT);
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel caption = new JLabel("<html><div style='width:560px'>" + detail + "</div></html>");
        caption.setFont(Theme.font(Font.PLAIN, 12));
        caption.setForeground(Theme.MUTED);
        caption.setAlignmentX(Component.LEFT_ALIGNMENT);
        text.add(heading);
        text.add(Box.createVerticalStrut(3));
        text.add(caption);

        row.add(number);
        row.add(text);
        row.add(Box.createHorizontalGlue());
        return row;
    }

    private static JLabel paragraph(String text) {
        JLabel label = new JLabel("<html><div style='width:660px'>" + text + "</div></html>");
        label.setFont(Theme.font(Font.PLAIN, 13));
        label.setForeground(Theme.TEXT);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return label;
    }

    private static JLabel mutedParagraph(String text) {
        JLabel label = paragraph(text);
        label.setFont(Theme.font(Font.PLAIN, 11));
        label.setForeground(Theme.FAINT);
        return label;
    }

    private static int addRow(JPanel form, int row, String label, Component field, String hint) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.anchor = GridBagConstraints.WEST;
        constraints.insets = new Insets(0, 0, 4, 14);
        constraints.gridx = 0;
        constraints.gridy = row;
        JLabel caption = new JLabel(label);
        caption.setFont(Theme.font(Font.BOLD, 11));
        caption.setForeground(Theme.MUTED);
        form.add(caption, constraints);

        constraints.gridx = 1;
        constraints.insets = new Insets(0, 0, 3, 0);
        field.setPreferredSize(new Dimension(320, 34));
        form.add(field, constraints);

        constraints.gridy = row + 1;
        constraints.insets = new Insets(0, 0, 14, 0);
        JLabel note = new JLabel(hint);
        note.setFont(Theme.font(Font.PLAIN, 10));
        note.setForeground(Theme.FAINT);
        form.add(note, constraints);
        return row + 2;
    }
}
