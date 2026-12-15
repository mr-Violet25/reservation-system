package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.InstallmentType;
import com.sergis.resort.model.PaymentMethod;
import com.sergis.resort.model.Permission;
import com.sergis.resort.model.User;
import com.sergis.resort.service.ReservationListItem;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Records a payment, or a refund when the user may issue one. */
public final class PaymentDialog extends JDialog {

    private final Services services;
    private final User actor;
    private final ReservationListItem reservation;
    private final Runnable onSaved;

    private final JLabel totalValue = new JLabel("-");
    private final JLabel paidValue = new JLabel("-");
    private final JLabel balanceValue = new JLabel("-");
    /** Latest summary from the service, kept so a mistyped amount can be caught before it is sent. */
    private BigDecimal currentTotal = BigDecimal.ZERO;
    private BigDecimal currentBalance = BigDecimal.ZERO;
    private final JTextField amountField = new JTextField(10);
    private final JComboBox<PaymentMethod> methodCombo = new JComboBox<>(PaymentMethod.values());
    private final JComboBox<InstallmentType> installmentCombo = new JComboBox<>(InstallmentType.values());
    private final JComboBox<Integer> monthsCombo = new JComboBox<>(new Integer[] { 3, 6, 12 });
    private final JPanel monthsRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
    private InstallmentType previousInstallmentType = InstallmentType.DOWN_PAYMENT;
    private final JTextField referenceField = new JTextField(14);
    private final JTextField noteField = new JTextField(20);
    private final JCheckBox refundCheck = new JCheckBox("Refund");
    private final JButton saveButton = new JButton("Save");

    private PaymentDialog(Window owner, Services services, User actor,
                          ReservationListItem reservation, Runnable onSaved) {
        super(owner, "Payment for reservation #" + reservation.id(), ModalityType.APPLICATION_MODAL);
        this.services = services;
        this.actor = actor;
        this.reservation = reservation;
        this.onSaved = onSaved;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(14, 20, 6, 20));
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.anchor = GridBagConstraints.WEST;
        constraints.insets = new Insets(0, 0, 10, 10);
        constraints.gridx = 0;
        constraints.gridy = 0;

        addRow(form, constraints, 0, "Guest", new JLabel(reservation.guestName()));
        addRow(form, constraints, 1, "Room", new JLabel(reservation.roomName()));

        JPanel summary = new JPanel(new GridBagLayout());
        summary.setOpaque(false);
        GridBagConstraints summaryConstraints = new GridBagConstraints();
        summaryConstraints.anchor = GridBagConstraints.WEST;
        summaryConstraints.insets = new Insets(0, 0, 2, 6);
        summaryConstraints.gridy = 0;
        summaryConstraints.gridx = 0;
        summary.add(summaryCaption("Total"), summaryConstraints);
        summaryConstraints.gridx = 1;
        summaryConstraints.insets = new Insets(0, 0, 2, 22);
        summary.add(totalValue, summaryConstraints);
        summaryConstraints.insets = new Insets(0, 0, 2, 6);
        summaryConstraints.gridx = 2;
        summary.add(summaryCaption("Paid"), summaryConstraints);
        summaryConstraints.gridx = 3;
        summaryConstraints.insets = new Insets(0, 0, 2, 22);
        summary.add(paidValue, summaryConstraints);
        summaryConstraints.insets = new Insets(0, 0, 2, 6);
        summaryConstraints.gridx = 4;
        summary.add(summaryCaption("Balance"), summaryConstraints);
        summaryConstraints.gridx = 5;
        summaryConstraints.insets = new Insets(0, 0, 2, 0);
        summary.add(balanceValue, summaryConstraints);
        for (JLabel label : new JLabel[] {totalValue, paidValue, balanceValue}) {
            label.setFont(Theme.font(Font.BOLD, 13));
            label.setForeground(Theme.TEXT);
        }
        addRow(form, constraints, 2, "Money", summary);

        JPanel amountRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        amountRow.add(amountField);
        JButton payBalanceButton = Ui.primary("Pay full balance");
        payBalanceButton.addActionListener(e -> {
            if (currentBalance.signum() > 0) {
                amountField.setText(currentBalance.toPlainString());
            }
        });
        amountRow.add(payBalanceButton);
        addRow(form, constraints, 3, "Amount *", amountRow);

        JPanel methodRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        methodRow.add(methodCombo);
        if (actor.role().has(Permission.REFUND_PAYMENT)) {
            refundCheck.setToolTipText("Record this amount as money returned to the guest");
            methodRow.add(refundCheck);
        }
        addRow(form, constraints, 4, "Method *", methodRow);

        addRow(form, constraints, 5, "Installment", installmentCombo);
        monthsRow.add(monthsCombo);
        addRow(form, constraints, 6, "Months", monthsRow);
        addRow(form, constraints, 7, "Reference", referenceField);
        addRow(form, constraints, 8, "Note", noteField);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.setOpaque(false);
        JButton cancelButton = new JButton("Cancel");
        cancelButton.addActionListener(e -> dispose());
        saveButton.addActionListener(e -> save());
        buttons.add(cancelButton);
        buttons.add(saveButton);

        form.setOpaque(false);
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        getContentPane().setBackground(Theme.SURFACE);
        top.add(Ui.dialogHeader("Record payment",
                "Reservation #" + reservation.id() + "  ·  " + reservation.guestName()),
                BorderLayout.NORTH);
        top.add(form, BorderLayout.CENTER);

        setLayout(new BorderLayout());
        add(top, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(saveButton);
        pack();
        setMinimumSize(new Dimension(520, getHeight()));
        setLocationRelativeTo(owner);
        Ui.installEscape(this);

        installmentCombo.addActionListener(e -> {
            updateInstallmentFields();
            splitBalance();
        });
        monthsCombo.addActionListener(e -> {
            if (installmentCombo.getSelectedItem() == InstallmentType.INSTALLMENT) {
                splitBalance();
            }
        });
        refundCheck.addActionListener(e -> {
            if (refundCheck.isSelected()) {
                previousInstallmentType = (InstallmentType) installmentCombo.getSelectedItem();
                installmentCombo.setSelectedItem(InstallmentType.OTHER);
                installmentCombo.setEnabled(false);
                monthsCombo.setEnabled(false);
            } else {
                installmentCombo.setEnabled(true);
                monthsCombo.setEnabled(true);
                installmentCombo.setSelectedItem(previousInstallmentType);
            }
            updateInstallmentFields();
            splitBalance();
        });

        updateInstallmentFields();
        loadSummary();
    }

    public static void show(Component parent, Services services, User actor,
                            ReservationListItem reservation, Runnable onSaved) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        new PaymentDialog(owner, services, actor, reservation, onSaved).setVisible(true);
    }

    private void loadSummary() {
        Async.run(this, () -> services.payments().summary(actor, reservation.id()), summary -> {
            currentTotal = summary.total();
            currentBalance = summary.balance();
            totalValue.setText(Ui.money(summary.total()));
            paidValue.setText(Ui.money(summary.paid()));
            balanceValue.setText(Ui.money(summary.balance()));
            splitBalance();
        });
    }

    private void save() {
        BigDecimal amount;
        try {
            amount = Ui.parseMoney(amountField.getText());
        } catch (NumberFormatException e) {
            Ui.info(this, "Enter the amount as a number, for example 1500.00.");
            return;
        }
        if (amount.signum() <= 0) {
            Ui.info(this, "Enter an amount greater than zero.");
            return;
        }
        boolean refund = refundCheck.isSelected();
        // Catch an obvious typo (for example 250000 instead of 25000) before it leaves
        // the dialog: a payment may not exceed what is still owed on this reservation.
        if (!refund && currentBalance.signum() > 0 && amount.compareTo(currentBalance) > 0) {
            Ui.info(this, "That is more than the outstanding balance of "
                    + Ui.money(currentBalance) + ". Check the amount and try again.");
            return;
        }
        BigDecimal signed = refund ? amount.negate() : amount;
        if (!Ui.confirm(this, "Record " + Ui.money(signed) + " against booking #"
                + reservation.id() + "?" + (refund ? "\n\nThis is recorded as a refund." : "\n\nOutstanding balance: "
                + Ui.money(currentBalance) + "."), "Confirm payment")) {
            return;
        }
        String reference = referenceField.getText();
        String note = noteField.getText();

        Async.run(saveButton, () -> {
            Integer months = (installmentCombo.getSelectedItem() == InstallmentType.INSTALLMENT)
                    ? (Integer) monthsCombo.getSelectedItem() : null;
            services.payments().record(actor, reservation.id(), signed,
                    (PaymentMethod) methodCombo.getSelectedItem(), reference, note,
                    (InstallmentType) installmentCombo.getSelectedItem(), months);
            return null;
        }, ignored -> {
            onSaved.run();
            dispose();
        }, this::handleFailure);
    }

    private void updateInstallmentFields() {
        InstallmentType type = (InstallmentType) installmentCombo.getSelectedItem();
        boolean isInstallment = type == InstallmentType.INSTALLMENT;
        monthsRow.setVisible(isInstallment);
        monthsRow.revalidate();
        monthsRow.repaint();
    }

    private void splitBalance() {
        if (currentBalance == null || currentBalance.signum() <= 0) {
            return;
        }
        InstallmentType type = (InstallmentType) installmentCombo.getSelectedItem();
        if (type == InstallmentType.DOWN_PAYMENT) {
            BigDecimal half = currentBalance.multiply(new BigDecimal("0.5")).setScale(2, RoundingMode.HALF_UP);
            amountField.setText(half.toPlainString());
        } else if (type == InstallmentType.INSTALLMENT) {
            int months = (Integer) monthsCombo.getSelectedItem();
            BigDecimal perMonth = currentBalance.divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_UP);
            amountField.setText(perMonth.toPlainString());
        }
    }

    private void handleFailure(Throwable error) {
        Ui.showError(this, error);
        loadSummary();
    }

    private static JLabel summaryCaption(String text) {
        JLabel label = new JLabel(text.toUpperCase(java.util.Locale.ROOT));
        label.setFont(Theme.font(Font.BOLD, 10));
        label.setForeground(Theme.MUTED);
        return label;
    }

    private static void addRow(JPanel form, GridBagConstraints constraints, int row,
                               String label, Component field) {
        constraints.gridy = row;
        constraints.gridx = 0;
        form.add(new JLabel(label), constraints);
        constraints.gridx = 1;
        constraints.insets = new Insets(0, 0, 10, 0);
        form.add(field, constraints);
        constraints.insets = new Insets(0, 0, 10, 10);
    }
}
