package com.sergis.resort.service;

import com.sergis.resort.model.InstallmentType;
import com.sergis.resort.model.Payment;
import com.sergis.resort.model.PaymentMethod;
import com.sergis.resort.model.PaymentStatus;
import com.sergis.resort.model.Permission;
import com.sergis.resort.model.Reservation;
import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.model.User;
import com.sergis.resort.security.Authz;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * Records payments and refunds. Entries are never edited or deleted: a mistake is corrected
 * with an opposite-sign entry and a note, so the money history stays auditable.
 */
public final class PaymentService {

    public static final String PAYMENT_RECORDED = "PAYMENT_RECORDED";
    public static final String PAYMENT_REFUNDED = "PAYMENT_REFUNDED";

    private final ReservationRepository reservations;
    private final PaymentRepository payments;
    private final AuditService audit;
    private final TransactionRunner transactions;

    public PaymentService(ReservationRepository reservations, PaymentRepository payments,
                          AuditService audit, TransactionRunner transactions) {
        this.reservations = Objects.requireNonNull(reservations, "reservations");
        this.payments = Objects.requireNonNull(payments, "payments");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.transactions = Objects.requireNonNull(transactions, "transactions");
    }

    /**
     * Records a payment (positive) or a refund (negative). A refund needs
     * {@link Permission#REFUND_PAYMENT} and may not exceed what has been paid so far.
     */
    /** @return the id of the new payment row */
    public int record(User actor, int reservationId, BigDecimal amount, PaymentMethod method,
                      String reference, String note, InstallmentType installmentType,
                      Integer installmentMonths)
            throws AccessDeniedException, BookingException {

        Authz.require(actor, Permission.RECORD_PAYMENT);
        if (amount == null || amount.signum() == 0) {
            throw new BookingException("Enter an amount to record.");
        }
        if (method == null) {
            throw new BookingException("Choose a payment method.");
        }

        Reservation reservation = reservations.findById(reservationId)
                .orElseThrow(() -> new BookingException("That reservation no longer exists."));

        BigDecimal amount2dp = amount.setScale(2, RoundingMode.HALF_UP);
        boolean refund = amount2dp.signum() < 0;
        // A cancelled booking takes no new money, but returning a deposit is exactly what
        // the cancellation path needs, so refunds stay allowed.
        if (reservation.status() == ReservationStatus.CANCELLED && !refund) {
            throw new BookingException("This reservation is cancelled; only refunds can be recorded.");
        }
        if (refund) {
            Authz.require(actor, Permission.REFUND_PAYMENT);
            BigDecimal paid = payments.sumForReservation(reservationId);
            if (amount2dp.abs().compareTo(paid) > 0) {
                throw new BookingException("The refund cannot exceed the " + paid.toPlainString()
                        + " already paid.");
            }
        } else {
            requireWithinBalance(amount2dp, reservation.total(),
                    payments.sumForReservation(reservationId));
        }

        String action = refund ? PAYMENT_REFUNDED : PAYMENT_RECORDED;
        return transactions.run(() -> {
            java.time.LocalDate nextDueDate = null;
            if (installmentType == InstallmentType.INSTALLMENT && installmentMonths != null
                    && installmentMonths > 0) {
                nextDueDate = java.time.LocalDate.now().plusMonths(1);
            }
            int id = payments.insert(reservationId, amount2dp, method, trim(reference), trim(note),
                    actor.id(), installmentType, installmentMonths, nextDueDate);
            audit.record(actor, action, "PAYMENT", id,
                    (refund ? "Refund " : "Payment ") + amount2dp.toPlainString()
                            + " via " + method);
            return id;
        });
    }

    /** Backwards-compatible overload that does not label the installment. */
    public int record(User actor, int reservationId, BigDecimal amount, PaymentMethod method,
                      String reference, String note)
            throws AccessDeniedException, BookingException {
        return record(actor, reservationId, amount, method, reference, note, null, null);
    }

    /** Backwards-compatible overload that labels the installment but no month term. */
    public int record(User actor, int reservationId, BigDecimal amount, PaymentMethod method,
                      String reference, String note, InstallmentType installmentType)
            throws AccessDeniedException, BookingException {
        return record(actor, reservationId, amount, method, reference, note, installmentType, null);
    }

    /**
     * A positive payment may not take a reservation past its total. Without this ceiling a
     * stray amount makes the balance negative, distorts the revenue reports and leaves a
     * credit a manager could then refund as if the guest had paid it.
     *
     * @throws BookingException when the amount is more than what is still owed
     */
    static void requireWithinBalance(BigDecimal amount, BigDecimal total, BigDecimal paid)
            throws BookingException {
        BigDecimal balance = total.subtract(paid).setScale(2, RoundingMode.HALF_UP);
        if (amount.compareTo(balance) <= 0) {
            return;
        }
        if (balance.signum() <= 0) {
            throw new BookingException("This reservation is already paid in full.");
        }
        throw new BookingException("That is more than the outstanding balance of "
                + balance.toPlainString() + ".");
    }

    /** The total, everything paid, the balance and the derived payment status. */
    public PaymentSummary summary(User actor, int reservationId)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.VIEW_RESERVATIONS);
        Reservation reservation = reservations.findById(reservationId)
                .orElseThrow(() -> new BookingException("That reservation no longer exists."));

        BigDecimal paid = payments.sumForReservation(reservationId);
        BigDecimal balance = reservation.total().subtract(paid);
        return new PaymentSummary(reservation.total(), paid, balance,
                PaymentStatus.of(reservation.total(), paid));
    }

    /** Installment payments whose next due date is on or before the given date. */
    public List<Payment> dueInstallments(User actor, java.time.LocalDate asOf)
            throws AccessDeniedException {
        Authz.require(actor, Permission.VIEW_RESERVATIONS);
        return payments.listDueInstallments(asOf);
    }

    /** Payment history, newest first, for the reservation details area. */
    public List<Payment> history(User actor, int reservationId) throws AccessDeniedException {
        Authz.require(actor, Permission.VIEW_RESERVATIONS);
        return payments.listForReservation(reservationId);
    }

    private static String trim(String value) {
        if (value == null) {
            return null;
        }
        String clean = value.trim();
        return clean.isEmpty() ? null : clean;
    }
}
