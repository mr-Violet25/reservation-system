package com.sergis.resort.ui;

import com.sergis.resort.model.User;
import com.sergis.resort.service.AuthService;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.geom.Path2D;

/** Sign-in window: an ink brand panel beside a quiet paper form. Closes with null on cancel. */
public final class LoginDialog extends JDialog {

    /** Credential inputs keep one calm blue frame, focused or not. */
    private static final Color FIELD_BORDER = new Color(0x2F, 0x6F, 0xB7);

    private final AuthService auth;
    private final JTextField usernameField = new JTextField(18);
    private final EyePasswordField passwordField = new EyePasswordField(18);
    private final JButton signInButton = new JButton("Sign in");
    private User result;

    LoginDialog(Window owner, AuthService auth) {
        super(owner, "Sign in", ModalityType.APPLICATION_MODAL);
        this.auth = auth;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setIconImage(Brand.appIcon());

        getContentPane().setBackground(Theme.SURFACE);
        setLayout(new BorderLayout());
        add(new BrandPanel(), BorderLayout.WEST);
        add(buildForm(), BorderLayout.CENTER);
        moveFocusOnEnter(usernameField, passwordField);

        getRootPane().setDefaultButton(signInButton);
        getRootPane().registerKeyboardAction(e -> dispose(),
                javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);

        setResizable(false);
        pack();
        setLocationRelativeTo(owner);
    }

    /** Shows the dialog and returns the signed-in user, or null when cancelled. */
    public static User show(Component parent, AuthService auth) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        LoginDialog dialog = new LoginDialog(owner, auth);
        dialog.setVisible(true);
        return dialog.result;
    }

    private JPanel buildForm() {
        JPanel form = new JPanel();
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.setBackground(Theme.SURFACE);
        form.setBorder(BorderFactory.createEmptyBorder(46, 44, 34, 44));

        JLabel overline = new JLabel("FRONT DESK CONSOLE");
        overline.setFont(Theme.font(Font.BOLD, 9));
        overline.setForeground(Theme.ACCENT);
        overline.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel title = new JLabel("Sign in");
        title.setFont(Theme.display(Font.PLAIN, 32));
        title.setForeground(Theme.TEXT);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel caption = new JLabel("Use your staff account to open the console.");
        caption.setFont(Theme.font(Font.PLAIN, 12));
        caption.setForeground(Theme.MUTED);
        caption.setAlignmentX(Component.LEFT_ALIGNMENT);

        usernameField.setFont(Theme.font(Font.PLAIN, 13));
        passwordField.setFont(Theme.font(Font.PLAIN, 13));
        passwordField.setEchoChar('•');
        blueBorder(usernameField);
        blueBorder(passwordField);

        JPanel fields = new JPanel();
        fields.setLayout(new BoxLayout(fields, BoxLayout.Y_AXIS));
        fields.setOpaque(false);
        fields.setAlignmentX(Component.LEFT_ALIGNMENT);
        addField(fields, "USERNAME", usernameField);
        addField(fields, "PASSWORD", passwordField);

        JButton cancel = new JButton("Cancel");
        cancel.addActionListener(e -> dispose());
        cancel.setPreferredSize(new Dimension(104, 38));
        Ui.primary(signInButton);
        signInButton.setPreferredSize(new Dimension(140, 38));
        signInButton.addActionListener(e -> signIn());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setOpaque(false);
        buttons.setAlignmentX(Component.LEFT_ALIGNMENT);
        buttons.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        buttons.add(cancel);
        buttons.add(signInButton);

        JLabel hint = new JLabel("No account? Ask a manager to create one.");
        hint.setFont(Theme.font(Font.PLAIN, 11));
        hint.setForeground(Theme.FAINT);
        hint.setAlignmentX(Component.LEFT_ALIGNMENT);

        form.add(overline);
        form.add(Box.createVerticalStrut(10));
        form.add(title);
        form.add(Box.createVerticalStrut(8));
        form.add(caption);
        form.add(Box.createVerticalStrut(30));
        form.add(fields);
        form.add(Box.createVerticalStrut(26));
        form.add(buttons);
        form.add(Box.createVerticalStrut(20));
        form.add(hint);
        return form;
    }

    /** Enter in {@code from} hands focus to {@code to} instead of triggering the default button. */
    private static void moveFocusOnEnter(JTextField from, JTextField to) {
        KeyStroke enter = KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0);
        from.getInputMap().put(enter, "move-focus-on-enter");
        from.getActionMap().put("move-focus-on-enter", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                to.requestFocusInWindow();
            }
        });
    }

    /** Keeps the stock field frame, but pins its edge to {@link #FIELD_BORDER} in every state. */
    private static void blueBorder(JTextField field) {
        String hex = String.format("%06X", FIELD_BORDER.getRGB() & 0xFFFFFF);
        field.putClientProperty("FlatLaf.style", "borderColor: #" + hex
                + "; focusedBorderColor: #" + hex);
    }

    private static void addField(JPanel form, String label, JTextField field) {
        JLabel caption = new JLabel(label);
        caption.setFont(Theme.font(Font.BOLD, 9));
        caption.setForeground(Theme.MUTED);
        caption.setAlignmentX(Component.LEFT_ALIGNMENT);

        field.setAlignmentX(Component.LEFT_ALIGNMENT);
        field.setPreferredSize(new Dimension(340, 38));
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));

        form.add(caption);
        form.add(Box.createVerticalStrut(6));
        form.add(field);
        form.add(Box.createVerticalStrut(16));
    }

    private void signIn() {
        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword());
        if (username.isEmpty() || password.isEmpty()) {
            Ui.info(this, "Enter your username and password.");
            return;
        }
        Async.run(signInButton, () -> auth.login(username, password), user -> {
            result = user;
            dispose();
        });
    }

    /**
     * Password input that keeps the username input's native field frame (same border, radius and
     * padding) and shows the clickable eye through FlatLaf's trailing icon slot.
     */
    private static final class EyePasswordField extends JPasswordField {

        private static final String TRAILING_ICON = "JTextField.trailingIcon";
        private static final int EYE_WIDTH = 44;
        private final Icon maskedEye = new EyeIcon(false);
        private final Icon openEye = new EyeIcon(true);
        private boolean revealed;

        EyePasswordField(int columns) {
            super(columns);
            putClientProperty(TRAILING_ICON, maskedEye);
            setToolTipText("Show password");
            Cursor hand = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR);
            Cursor text = Cursor.getPredefinedCursor(Cursor.TEXT_CURSOR);
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (overEye(e.getX())) {
                        toggle();
                    }
                }
            });
            addMouseMotionListener(new MouseMotionAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    setCursor(overEye(e.getX()) ? hand : text);
                }
            });
        }

        private boolean overEye(int x) {
            return x >= getWidth() - EYE_WIDTH;
        }

        private void toggle() {
            revealed = !revealed;
            setEchoChar(revealed ? (char) 0 : '•');
            putClientProperty(TRAILING_ICON, revealed ? openEye : maskedEye);
            setToolTipText(revealed ? "Hide password" : "Show password");
        }
    }

    /** Eye toggle: open when the password is revealed, struck through when it is masked. */
    private static final class EyeIcon implements Icon {

        private final boolean open;

        EyeIcon(boolean open) {
            this.open = open;
        }

        @Override
        public void paintIcon(Component c, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                g.translate(x, y);
                g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND,
                        BasicStroke.JOIN_ROUND));
                g.setColor(Theme.MUTED);
                Path2D almond = new Path2D.Double();
                almond.moveTo(1.5, 9);
                almond.quadTo(9, 2.5, 16.5, 9);
                almond.quadTo(9, 15.5, 1.5, 9);
                almond.closePath();
                g.draw(almond);
                g.fillOval(6, 6, 6, 6);
                if (!open) {
                    g.drawLine(3, 15, 15, 3);
                }
            } finally {
                g.dispose();
            }
        }

        @Override
        public int getIconWidth() {
            return 18;
        }

        @Override
        public int getIconHeight() {
            return 18;
        }
    }

    /** Ink brand panel with a tide-line motif behind the wordmark. */
    private static final class BrandPanel extends JPanel {

        BrandPanel() {
            setOpaque(false);
            setLayout(new BorderLayout());
            setBorder(BorderFactory.createEmptyBorder(38, 34, 32, 34));
            setPreferredSize(new Dimension(348, 560));

            JPanel row = new JPanel();
            row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
            row.setOpaque(false);

            JLabel tile = new JLabel(Brand.mark(30, Theme.SIDEBAR_BG));
            tile.setOpaque(true);
            tile.setBackground(Theme.SIDEBAR_TEXT);
            tile.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
            tile.putClientProperty("JComponent.roundRect", true);
            tile.setAlignmentY(Component.CENTER_ALIGNMENT);

            JPanel names = new JPanel();
            names.setLayout(new BoxLayout(names, BoxLayout.Y_AXIS));
            names.setOpaque(false);
            JLabel name = new JLabel("Sergi's");
            name.setFont(Theme.display(Font.PLAIN, 26));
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
            add(row, BorderLayout.NORTH);

            JPanel statement = new JPanel();
            statement.setLayout(new BoxLayout(statement, BoxLayout.Y_AXIS));
            statement.setOpaque(false);
            JLabel lineOne = new JLabel("A quieter way to run");
            lineOne.setFont(Theme.display(Font.PLAIN, 24));
            lineOne.setForeground(Theme.SIDEBAR_TEXT);
            lineOne.setAlignmentX(Component.LEFT_ALIGNMENT);
            JLabel lineTwo = new JLabel("the shoreline.");
            lineTwo.setFont(Theme.display(Font.ITALIC, 24));
            lineTwo.setForeground(Theme.ACCENT_SOFT);
            lineTwo.setAlignmentX(Component.LEFT_ALIGNMENT);
            statement.add(Box.createVerticalGlue());
            statement.add(lineOne);
            statement.add(Box.createVerticalStrut(3));
            statement.add(lineTwo);
            statement.add(Box.createVerticalStrut(14));
            JLabel note = new JLabel("<html>Arrivals, rooms and guest messages<br>in one calm place.</html>");
            note.setFont(Theme.font(Font.PLAIN, 11));
            note.setForeground(Theme.SIDEBAR_MUTED);
            note.setAlignmentX(Component.LEFT_ALIGNMENT);
            statement.add(note);
            statement.add(Box.createVerticalGlue());
            add(statement, BorderLayout.CENTER);

            JPanel meta = new JPanel();
            meta.setLayout(new BoxLayout(meta, BoxLayout.Y_AXIS));
            meta.setOpaque(false);
            JLabel place = new JLabel("PALOMPON  ·  LEYTE");
            place.setFont(Theme.font(Font.BOLD, 9));
            place.setForeground(Theme.SIDEBAR_MUTED);
            place.setAlignmentX(Component.LEFT_ALIGNMENT);
            JLabel coordinates = new JLabel("11.0720° N  ·  124.3829° E");
            coordinates.setFont(Theme.mono(Font.PLAIN, 9));
            coordinates.setForeground(Theme.SIDEBAR_MUTED);
            coordinates.setAlignmentX(Component.LEFT_ALIGNMENT);
            meta.add(place);
            meta.add(Box.createVerticalStrut(5));
            meta.add(coordinates);
            add(meta, BorderLayout.SOUTH);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                int width = getWidth();
                int height = getHeight();
                g.setColor(Theme.SIDEBAR_BG);
                g.fillRect(0, 0, width, height);
                g.setStroke(new BasicStroke(1f));
                g.setColor(new Color(233, 142, 108, 42));
                g.drawOval(width - 150, height - 250, 320, 320);
                g.setColor(new Color(233, 142, 108, 26));
                g.drawOval(width - 96, height - 196, 212, 212);
                g.setColor(new Color(241, 233, 219, 22));
                g.fillRect(0, height - 1, width, 1);
            } finally {
                g.dispose();
            }
            super.paintComponent(graphics);
        }
    }
}
