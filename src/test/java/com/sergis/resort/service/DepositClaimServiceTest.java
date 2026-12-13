package com.sergis.resort.service;

import com.sergis.resort.model.DepositClaim;
import com.sergis.resort.model.PaymentMethod;
import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A website deposit only reaches the ledger when a staff member accepts it. */
class DepositClaimServiceTest {

    private final InMemoryClaimRepository claims = new InMemoryClaimRepository();
    private final InMemoryReservationRepository reservations = new InMemoryReservationRepository();
    private final InMemoryPaymentRepository payments = new InMemoryPaymentRepository();
    private final InMemoryAuditRepository audit = new InMemoryAuditRepository();
    private final User desk = new User(1, "ana", "Ana", Role.FRONT_DESK, true,
            LocalDateTime.now(), null);

    private DepositClaimService service;
    private int reservationId;

    @BeforeEach
    void setUp() {
        service = new DepositClaimService(claims, reservations, payments,
                new AuditService(audit), new ImmediateTransactionRunner());
        reservationId = reservations.seed(1, 1, LocalDate.now().plusDays(5),
                LocalDate.now().plusDays(7), ReservationStatus.CONFIRMED,
                new BigDecimal("4000.00"), new BigDecimal("4000.00")).id();
    }

    @Test
    void acceptingPostsThePaymentAndAuditsIt() throws Exception {
        int claimId = claims.add(reservationId, new BigDecimal("1000.00"), "GCASH-123");

        service.accept(desk, claimId);

        assertEquals(1, payments.listForReservation(reservationId).size());
        assertEquals(0, new BigDecimal("1000.00").compareTo(
                payments.sumForReservation(reservationId)));
        assertTrue(claims.findPending(claimId).isEmpty());
        assertTrue(audit.page(null, null, null, DepositClaimService.DEPOSIT_CLAIM_ACCEPTED, 0, 10)
                .size() == 1);
        assertTrue(audit.page(null, null, null, PaymentService.PAYMENT_RECORDED, 0, 10)
                .size() == 1);
    }

    @Test
    void aClaimCanOnlyBeAcceptedOnce() throws Exception {
        int claimId = claims.add(reservationId, new BigDecimal("500.00"), "MAYA-9");

        service.accept(desk, claimId);

        BookingException again = assertThrows(BookingException.class,
                () -> service.accept(desk, claimId));
        assertTrue(again.getMessage().contains("already reviewed"));
        assertEquals(1, payments.listForReservation(reservationId).size());
    }

    @Test
    void aCancelledBookingMustBeRefusedNotAccepted() {
        int cancelled = reservations.seed(1, 1, LocalDate.now().plusDays(10),
                LocalDate.now().plusDays(12), ReservationStatus.CANCELLED,
                new BigDecimal("3000.00"), new BigDecimal("3000.00")).id();
        int claimId = claims.add(cancelled, new BigDecimal("500.00"), "GCASH-777");

        assertThrows(BookingException.class, () -> service.accept(desk, claimId));
        assertEquals(0, payments.listForReservation(cancelled).size());
        assertTrue(claims.findPending(claimId).isPresent(), "claim stays for a human");
    }

    @Test
    void aReferenceAlreadyOnTheLedgerCannotBeAccepted() throws Exception {
        payments.insert(reservationId, new BigDecimal("1000.00"), PaymentMethod.GCASH,
                "GCASH-123", "already verified", desk.id());
        int claimId = claims.add(reservationId, new BigDecimal("1000.00"), "GCASH-123");

        BookingException error = assertThrows(BookingException.class,
                () -> service.accept(desk, claimId));

        assertTrue(error.getMessage().contains("already recorded"));
        assertEquals(1, payments.listForReservation(reservationId).size());
        assertTrue(claims.findPending(claimId).isPresent(), "the claim stays for a human");
    }

    @Test
    void aClaimAboveTheOutstandingBalanceIsRefused() throws Exception {
        payments.insert(reservationId, new BigDecimal("3500.00"), PaymentMethod.CASH,
                null, "front desk deposit", desk.id());
        int claimId = claims.add(reservationId, new BigDecimal("1000.00"), "GCASH-999");

        BookingException error = assertThrows(BookingException.class,
                () -> service.accept(desk, claimId));

        assertTrue(error.getMessage().contains("outstanding balance"));
        assertEquals(1, payments.listForReservation(reservationId).size());
    }

    @Test
    void aVerifiedDepositBelowHalfDoesNotConfirmTheBooking() throws Exception {
        int pending = reservations.seed(1, 1, LocalDate.now().plusDays(20),
                LocalDate.now().plusDays(22), ReservationStatus.PENDING,
                new BigDecimal("4000.00"), new BigDecimal("4000.00")).id();
        int claimId = claims.add(pending, new BigDecimal("1000.00"), "GCASH-555");

        service.accept(desk, claimId);

        assertEquals(ReservationStatus.PENDING,
                reservations.findById(pending).orElseThrow().status());
        assertEquals(0, new BigDecimal("1000.00").compareTo(
                payments.sumForReservation(pending)));
    }

    @Test
    void aVerifiedDownpaymentOfHalfConfirmsTheBooking() throws Exception {
        int pending = reservations.seed(1, 1, LocalDate.now().plusDays(30),
                LocalDate.now().plusDays(32), ReservationStatus.PENDING,
                new BigDecimal("4000.00"), new BigDecimal("4000.00")).id();
        int claimId = claims.add(pending, new BigDecimal("2000.00"), "GCASH-777");

        service.accept(desk, claimId);

        assertEquals(ReservationStatus.CONFIRMED,
                reservations.findById(pending).orElseThrow().status());
    }

    @Test
    void refusingNeedsAReasonAndPostsNothing() throws Exception {
        int claimId = claims.add(reservationId, new BigDecimal("500.00"), "GCASH-000");

        assertThrows(BookingException.class, () -> service.reject(desk, claimId, "  "));

        service.reject(desk, claimId, "No such reference in GCash");
        assertEquals(0, payments.listForReservation(reservationId).size());
        assertTrue(claims.findPending(claimId).isEmpty());
        assertTrue(audit.page(null, null, null, DepositClaimService.DEPOSIT_CLAIM_REJECTED,
                0, 10).get(0).details().contains("No such reference"));
    }

    /** Minimal in-memory claim store, matching the SQL status transition guard. */
    private static final class InMemoryClaimRepository implements DepositClaimRepository {

        private final List<DepositClaim> rows = new ArrayList<>();
        private int nextId = 1;
        private final List<Integer> reviewed = new ArrayList<>();

        int add(int reservationId, BigDecimal amount, String reference) {
            int id = nextId++;
            rows.add(new DepositClaim(id, reservationId, "Smoke Guest", "Cottage A", amount,
                    PaymentMethod.GCASH, reference, null, LocalDateTime.now()));
            return id;
        }

        @Override
        public List<DepositClaim> pending() {
            return rows.stream().filter(row -> !reviewed.contains(row.id())).toList();
        }

        @Override
        public Optional<DepositClaim> findPending(int id) {
            return pending().stream().filter(row -> row.id() == id).findFirst();
        }

        @Override
        public int markAccepted(int id, int reviewedBy) {
            return review(id);
        }

        @Override
        public int markRejected(int id, int reviewedBy) {
            return review(id);
        }

        private int review(int id) {
            if (reviewed.contains(id)) {
                return 0;
            }
            reviewed.add(id);
            return 1;
        }
    }
}
