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
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.datatransfer.StringSelection;

/**
 * Read-only window for the legal documents. Terms of use and the privacy notice are long, so
 * they scroll instead of being squeezed into a message box, and can be copied for a guest or
 * for the resort's records.
 */
public final class LegalDialog extends JDialog {

    private LegalDialog(Window owner, String title, String subtitle, String body) {
        super(owner, title, ModalityType.APPLICATION_MODAL);
        setIconImage(Brand.appIcon());
        getContentPane().setBackground(Theme.SURFACE);
        setLayout(new BorderLayout());

        add(Ui.dialogHeader(title, subtitle), BorderLayout.NORTH);

        JTextArea text = new JTextArea(body);
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setFont(Theme.font(java.awt.Font.PLAIN, 12));
        text.setForeground(Theme.TEXT);
        text.setBackground(Theme.SURFACE);
        text.setCaretPosition(0);
        text.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        JScrollPane scroll = new JScrollPane(text);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER_SOFT));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.setPreferredSize(new Dimension(700, 440));

        JPanel document = new JPanel(new BorderLayout());
        document.setOpaque(false);
        document.setBorder(BorderFactory.createEmptyBorder(0, 22, 0, 22));
        document.add(scroll, BorderLayout.CENTER);
        add(document, BorderLayout.CENTER);

        JButton copy = new JButton("Copy text");
        copy.addActionListener(e -> copy(body));
        JButton close = Ui.primary("Close");
        close.addActionListener(e -> dispose());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setOpaque(false);
        buttons.setBorder(BorderFactory.createEmptyBorder(14, 22, 18, 22));
        buttons.add(copy);
        buttons.add(close);
        add(buttons, BorderLayout.SOUTH);

        getRootPane().setDefaultButton(close);
        Ui.installEscape(this);
        setSize(780, 700);
        setMinimumSize(new Dimension(620, 480));
        setLocationRelativeTo(owner);
    }

    public static void open(Component parent, String title, String subtitle, String body) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        new LegalDialog(owner, title, subtitle, body).setVisible(true);
    }

    private void copy(String body) {
        Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(body), null);
        Ui.info(this, "The document was copied to the clipboard.");
    }
}
