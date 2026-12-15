package com.sergis.resort.service;

import com.sergis.resort.model.DepositClaim;
import com.sergis.resort.model.InstallmentType;
import com.sergis.resort.model.Permission;
import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.model.User;
import com.sergis.resort.security.Authz;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * Turns a guest's unverified online deposit into a real payment, or refuses it.
 *
 * <p>Nothing is posted to the ledger from the website, so a fake reference cannot mark a
 * booking as paid. Accepting a claim writes the payment and the audit entries in one
 * transaction.
 */
public final class DepositClaimService {

    public static final String DEPOSIT_CLAIM_ACCEPTED = "DEPOSIT_CLAIM_ACCEPTED";
    public static final String DEPOSIT_CLAIM_REJECTED = "DEPOSIT_CLAIM_REJECTED";

    /** Half the stay is the downpayment a pending online booking needs to be confirmed. */
    private static final BigDecimal TWO = new BigDecimal("2");

    private final DepositClaimRepository claims;
    private final ReservationRepository reservations;
    private final PaymentRepository payments;
    private final AuditService audit;
    private final TransactionRunner transactions;

    public DepositClaimService(DepositClaimRepository claims, ReservationRepository reservations,
                               PaymentRepository payments, AuditService audit,
                               TransactionRunner transactions) {
        this.claims = Objects.requireNonNull(claims, "claims");
        this.reservations = Objects.requireNonNull(reservations, "reservations");
        this.payments = Objects.requireNonNull(payments, "payments");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.transactions = Objects.requireNonNull(transactions, "transactions");
    }

    public List<DepositClaim> pending(User actor) throws AccessDeniedException {
        Authz.require(actor, Permission.RECORD_PAYMENT);
        return claims.pending();
    }

    /** Posts the claimed amount as a payment and marks the claim accepted. */
    public void accept(User actor, int claimId) throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.RECORD_PAYMENT);
        transactions.run(() -> {
            DepositClaim claim = claims.findPending(claimId)
                    .orElseThrow(() -> new BookingException(
                            "This deposit was already reviewed. Refresh to see the latest list."));
            var reservation = reservations.findById(claim.reservationId())
                    .orElseThrow(() -> new BookingException("That reservation no longer exists."));
            if (reservation.status() == ReservationStatus.CANCELLED) {
                throw new BookingException(
                        "This booking is cancelled; reject the deposit instead of accepting it.");
            }
            BigDecimal amount = claim.amount().setScale(2, RoundingMode.HALF_UP);
            // One transfer reference means one payment: accepting the same GCash or Maya
            // reference twice would post the money again for nothing.
            if (payments.existsByReference(claim.method(), claim.reference())) {
                throw new BookingException("That " + claim.method() + " reference ("
                        + claim.reference() + ") is already recorded as a payment. "
                        + "Reject this claim instead of accepting it.");
            }
            PaymentService.requireWithinBalance(amount, reservation.total(),
                    payments.sumForReservation(claim.reservationId()));
            if (claims.markAccepted(claimId, actor.id()) == 0) {
                throw new BookingException("Another user just reviewed this deposit. Refresh.");
            }
            Integer claimMonths = claim.installmentMonths();
            java.time.LocalDate nextDueDate = null;
            if (claim.installmentType() == InstallmentType.INSTALLMENT && claimMonths != null
                    && claimMonths > 0) {
                nextDueDate = java.time.LocalDate.now().plusMonths(1);
            }
            int paymentId = payments.insert(claim.reservationId(), amount, claim.method(),
                    claim.reference(), "Online deposit verified", actor.id(),
                    claim.installmentType(), claimMonths, nextDueDate);
            // A verified downpayment confirms a pending online booking, but only once the
            // ledger covers at least half the stay. An installment plan is settled over
            // time, so it confirms even below the half threshold. Accepting a smaller
            // transfer still posts it (the guest did pay) without confirming a booking
            // the rule says is unpaid.
            BigDecimal paidAfter = payments.sumForReservation(claim.reservationId());
            boolean installment = claim.installmentType() == InstallmentType.INSTALLMENT
                    || payments.listForReservation(claim.reservationId()).stream()
                            .anyMatch(payment -> payment.installmentType() == InstallmentType.INSTALLMENT);
            if (installment || paidAfter.multiply(TWO).compareTo(reservation.total()) >= 0) {
                reservations.updateStatus(claim.reservationId(), ReservationStatus.PENDING,
                        ReservationStatus.CONFIRMED);
            }
            audit.record(actor, PaymentService.PAYMENT_RECORDED, "PAYMENT", paymentId,
                    "Online deposit " + amount.toPlainString() + " via " + claim.method()
                            + " (ref " + claim.reference() + ")");
            audit.record(actor, DEPOSIT_CLAIM_ACCEPTED, "RESERVATION", claim.reservationId(),
                    "Deposit " + amount.toPlainString() + " accepted, ref " + claim.reference());
            return null;
        });
    }

    public void reject(User actor, int claimId, String reason)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.RECORD_PAYMENT);
        String cleanReason = reason == null ? "" : reason.trim();
        if (cleanReason.isEmpty()) {
            throw new BookingException("Say why the deposit was refused so the next shift knows.");
        }
        transactions.run(() -> {
            DepositClaim claim = claims.findPending(claimId)
                    .orElseThrow(() -> new BookingException(
                            "This deposit was already reviewed. Refresh to see the latest list."));
            if (claims.markRejected(claimId, actor.id()) == 0) {
                throw new BookingException("Another user just reviewed this deposit. Refresh.");
            }
            audit.record(actor, DEPOSIT_CLAIM_REJECTED, "RESERVATION", claim.reservationId(),
                    "Deposit claim " + claim.reference() + " refused: " + cleanReason);
            return null;
        });
    }
}
