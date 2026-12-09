package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.DepositClaim;
import com.sergis.resort.model.User;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.util.List;

/**
 * Deposits declared on the website, waiting for the desk to check the GCash/Maya reference.
 * Accepting one posts it to the payment ledger; rejecting it leaves the booking unpaid.
 */
public final class DepositClaimsDialog extends JDialog {

    private final Services services;
    private final User actor;
    private final Runnable onChanged;
    private final ClaimTableModel model = new ClaimTableModel();
    private final JTable table = new JTable(model);
    private final JButton acceptButton = Ui.primary("Accept deposit");
    private final JButton rejectButton = new JButton("Refuse");
    private final JButton proofButton = new JButton("View proof");

    private DepositClaimsDialog(Window owner, Services services, User actor, Runnable onChanged) {
        super(owner, "Online deposits", ModalityType.APPLICATION_MODAL);
        this.services = services;
        this.actor = actor;
        this.onChanged = onChanged;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        Ui.styleTable(table);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        int[] widths = {170, 140, 110, 150, 110, 140};
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }
        table.getColumnModel().getColumn(4).setCellRenderer(Ui.moneyRenderer());
        for (int column : new int[] {0, 1, 2, 3, 5}) {
            table.getColumnModel().getColumn(column).setCellRenderer(Ui.paddedTextRenderer());
        }

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        footer.setOpaque(false);
        JButton refresh = new JButton("Refresh");
        JButton close = new JButton("Close");
        close.addActionListener(e -> dispose());
        footer.add(refresh);
        footer.add(proofButton);
        footer.add(rejectButton);
        footer.add(acceptButton);
        footer.add(close);

        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(Ui.dialogHeader("Online deposits",
                "Check the reference in GCash, Maya or the bank, then accept it here."),
                BorderLayout.NORTH);

        JPanel south = new JPanel(new BorderLayout());
        south.setOpaque(false);
        south.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        south.add(footer, BorderLayout.EAST);

        getContentPane().setBackground(Theme.CANVAS);
        setLayout(new BorderLayout(0, 12));
        ((javax.swing.JComponent) getContentPane())
                .setBorder(BorderFactory.createEmptyBorder(0, 14, 14, 14));
        add(north, BorderLayout.NORTH);
        add(Ui.card(Ui.tableScroll(table)), BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);

        acceptButton.addActionListener(e -> accept());
        rejectButton.addActionListener(e -> reject());
        proofButton.addActionListener(e -> viewProof());
        refresh.addActionListener(e -> refresh());
        table.getSelectionModel().addListSelectionListener(e -> updateButtons());
        Ui.installEscape(this);

        updateButtons();
        refresh();
        pack();
        setMinimumSize(new Dimension(860, 470));
        setLocationRelativeTo(owner);
    }

    public static void show(java.awt.Component parent, Services services, User actor,
                            Runnable onChanged) {
        Window owner = parent == null ? null : javax.swing.SwingUtilities.getWindowAncestor(parent);
        new DepositClaimsDialog(owner, services, actor, onChanged).setVisible(true);
    }

    private void refresh() {
        Async.run(table, () -> services.depositClaims().pending(actor), claims -> {
            model.setRows(claims);
            updateButtons();
        });
    }

    private DepositClaim selected() {
        int row = table.getSelectedRow();
        return row < 0 ? null : model.get(table.convertRowIndexToModel(row));
    }

    private void updateButtons() {
        boolean has = selected() != null;
        acceptButton.setEnabled(has);
        rejectButton.setEnabled(has);
        proofButton.setEnabled(has && selected().proof() != null && !selected().proof().isBlank());
    }

    private void viewProof() {
        DepositClaim claim = selected();
        if (claim == null || claim.proof() == null || claim.proof().isBlank()) {
            return;
        }
        String proof = claim.proof().trim();
        if (proof.startsWith("data:")) {
            int comma = proof.indexOf(',');
            if (comma > 0) {
                try {
                    byte[] bytes = java.util.Base64.getDecoder().decode(proof.substring(comma + 1));
                    javax.swing.ImageIcon icon = new javax.swing.ImageIcon(bytes);
                    javax.swing.JLabel label = new javax.swing.JLabel(icon);
                    javax.swing.JOptionPane.showMessageDialog(this, label, "Deposit proof", javax.swing.JOptionPane.PLAIN_MESSAGE);
                    return;
                } catch (IllegalArgumentException ignored) {
                    // fall through to text
                }
            }
        }
        javax.swing.JOptionPane.showMessageDialog(this, proof, "Deposit proof", javax.swing.JOptionPane.INFORMATION_MESSAGE);
    }

    private void accept() {
        DepositClaim claim = selected();
        if (claim == null) {
            return;
        }
        if (!Ui.confirm(this, "Accept " + Ui.money(claim.amount()) + " from "
                + claim.guestName() + " (" + claim.method() + ", ref " + claim.reference()
                + ")?\n\nThis posts it as a payment on booking #" + claim.reservationId() + ".",
                "Accept deposit")) {
            return;
        }
        Async.run(acceptButton, () -> {
            services.depositClaims().accept(actor, claim.id());
            return null;
        }, ignored -> {
            refresh();
            if (onChanged != null) {
                onChanged.run();
            }
        });
    }

    private void reject() {
        DepositClaim claim = selected();
        if (claim == null) {
            return;
        }
        String reason = Ui.prompt(this, "Why is this deposit being refused?", "Refuse deposit");
        if (reason == null) {
            return;
        }
        Async.run(rejectButton, () -> {
            services.depositClaims().reject(actor, claim.id(), reason);
            return null;
        }, ignored -> refresh());
    }

    private static final class ClaimTableModel extends AbstractTableModel {

        private static final String[] COLUMNS =
                {"Guest", "Room", "Method", "Reference", "Amount", "Declared"};
        private List<DepositClaim> rows = List.of();

        void setRows(List<DepositClaim> rows) {
            this.rows = List.copyOf(rows);
            fireTableDataChanged();
        }

        DepositClaim get(int index) {
            return rows.get(index);
        }

        @Override
        public int getRowCount() {
            return rows.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMNS[column];
        }

        @Override
        public Class<?> getColumnClass(int columnIndex) {
            return columnIndex == 4 ? java.math.BigDecimal.class : String.class;
        }

        @Override
        public Object getValueAt(int rowIndex, int columnIndex) {
            DepositClaim claim = rows.get(rowIndex);
            return switch (columnIndex) {
                case 0 -> claim.guestName();
                case 1 -> claim.roomName();
                case 2 -> claim.method().name().replace('_', ' ');
                case 3 -> claim.reference();
                case 4 -> claim.amount();
                default -> Ui.dateTime(claim.createdAt());
            };
        }
    }
}
