package com.sergis.resort.service;

import com.sergis.resort.model.PaymentMethod;
import com.sergis.resort.model.PaymentStatus;
import com.sergis.resort.model.Reservation;
import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentServiceTest {

    private InMemoryReservationRepository reservations;
    private InMemoryPaymentRepository payments;
    private InMemoryAuditRepository auditRepository;
    private PaymentService service;
    private Reservation reservation;
    private User frontDesk;
    private User manager;

    @BeforeEach
    void setUp() {
        reservations = new InMemoryReservationRepository();
        payments = new InMemoryPaymentRepository();
        auditRepository = new InMemoryAuditRepository();
        service = new PaymentService(reservations, payments,
                new AuditService(auditRepository), new ImmediateTransactionRunner());

        reservation = reservations.seed(1, 1, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 4),
                ReservationStatus.CONFIRMED, new BigDecimal("7500.00"), new BigDecimal("7500.00"));
        frontDesk = new User(1, "desk", "Desk", Role.FRONT_DESK, true, LocalDateTime.now(), null);
        manager = new User(2, "manager", "Manager", Role.MANAGER, true, LocalDateTime.now(), null);
    }

    @Test
    void aZeroAmountIsRejected() {
        assertThrows(BookingException.class, () -> service.record(frontDesk, reservation.id(),
                BigDecimal.ZERO, PaymentMethod.CASH, null, null));
    }

    @Test
    void aPaymentIsRecordedAndAudited() throws Exception {
        int id = service.record(frontDesk, reservation.id(), new BigDecimal("2000"),
                PaymentMethod.GCASH, "REF-1", "Deposit");

        assertTrue(id > 0);
        assertEquals(new BigDecimal("2000.00"), payments.sumForReservation(reservation.id()));
        assertEquals(PaymentService.PAYMENT_RECORDED, auditRepository.last().action());
    }

    @Test
    void refundsNeedTheRefundPermission() throws Exception {
        service.record(frontDesk, reservation.id(), new BigDecimal("2000"),
                PaymentMethod.CASH, null, null);

        assertThrows(AccessDeniedException.class, () -> service.record(frontDesk, reservation.id(),
                new BigDecimal("-500"), PaymentMethod.CASH, null, null));
    }

    @Test
    void aRefundCannotExceedTheAmountPaid() throws Exception {
        service.record(frontDesk, reservation.id(), new BigDecimal("1000"),
                PaymentMethod.CASH, null, null);

        assertThrows(BookingException.class, () -> service.record(manager, reservation.id(),
                new BigDecimal("-1500"), PaymentMethod.CASH, null, null));
    }

    @Test
    void aManagerCanRefundWithinTheAmountPaid() throws Exception {
        service.record(frontDesk, reservation.id(), new BigDecimal("1000"),
                PaymentMethod.CASH, null, null);
        service.record(manager, reservation.id(), new BigDecimal("-400"),
                PaymentMethod.CASH, null, "Guest cancelled one night");

        assertEquals(new BigDecimal("600.00"), payments.sumForReservation(reservation.id()));
        assertEquals(PaymentService.PAYMENT_REFUNDED, auditRepository.last().action());
    }

    @Test
    void cancelledReservationsTakeNoNewPayments() throws Exception {
        Reservation cancelled = reservations.seed(1, 1, LocalDate.of(2026, 12, 10),
                LocalDate.of(2026, 12, 12), ReservationStatus.CANCELLED,
                new BigDecimal("5000.00"), new BigDecimal("5000.00"));

        assertThrows(BookingException.class, () -> service.record(frontDesk, cancelled.id(),
                new BigDecimal("100"), PaymentMethod.CASH, null, null));
    }

    @Test
    void aCancelledReservationCanStillBeRefunded() throws Exception {
        Reservation cancelled = reservations.seed(1, 1, LocalDate.of(2026, 12, 10),
                LocalDate.of(2026, 12, 12), ReservationStatus.CANCELLED,
                new BigDecimal("5000.00"), new BigDecimal("5000.00"));
        payments.insert(cancelled.id(), new BigDecimal("1500.00"), PaymentMethod.CASH,
                null, "deposit", frontDesk.id());

        service.record(manager, cancelled.id(), new BigDecimal("-1500"), PaymentMethod.CASH,
                null, "Booking cancelled");

        assertEquals(0, payments.sumForReservation(cancelled.id()).signum());
    }

    @Test
    void theSummaryDerivesUnpaidPartialAndPaid() throws Exception {
        PaymentSummary unpaid = service.summary(frontDesk, reservation.id());
        assertEquals(PaymentStatus.UNPAID, unpaid.status());
        assertEquals(new BigDecimal("7500.00"), unpaid.balance());

        service.record(frontDesk, reservation.id(), new BigDecimal("2500"),
                PaymentMethod.MAYA, null, null);
        PaymentSummary partial = service.summary(frontDesk, reservation.id());
        assertEquals(PaymentStatus.PARTIAL, partial.status());
        assertEquals(new BigDecimal("5000.00"), partial.balance());

        service.record(frontDesk, reservation.id(), new BigDecimal("5000"),
                PaymentMethod.BANK_TRANSFER, null, null);
        PaymentSummary paid = service.summary(frontDesk, reservation.id());
        assertEquals(PaymentStatus.PAID, paid.status());
        assertEquals(0, paid.balance().signum());
    }

    @Test
    void aPaymentCannotExceedTheOutstandingBalance() throws Exception {
        service.record(frontDesk, reservation.id(), new BigDecimal("2500"),
                PaymentMethod.CASH, null, null);

        BookingException error = assertThrows(BookingException.class,
                () -> service.record(frontDesk, reservation.id(), new BigDecimal("5000.01"),
                        PaymentMethod.CASH, null, null));

        assertTrue(error.getMessage().contains("5000.00"));
        assertEquals(new BigDecimal("2500.00"), payments.sumForReservation(reservation.id()));
    }

    @Test
    void theExactBalanceIsAcceptedAndNothingMore() throws Exception {
        service.record(frontDesk, reservation.id(), new BigDecimal("7500.00"),
                PaymentMethod.CASH, null, null);
        assertEquals(PaymentStatus.PAID,
                service.summary(frontDesk, reservation.id()).status());

        BookingException error = assertThrows(BookingException.class,
                () -> service.record(frontDesk, reservation.id(), new BigDecimal("0.01"),
                        PaymentMethod.CASH, null, null));
        assertTrue(error.getMessage().contains("already paid in full"));
        assertEquals(new BigDecimal("7500.00"), payments.sumForReservation(reservation.id()));
    }

    @Test
    void historyIsAvailableToViewers() throws Exception {
        service.record(frontDesk, reservation.id(), new BigDecimal("1000"),
                PaymentMethod.CASH, null, "first");
        service.record(frontDesk, reservation.id(), new BigDecimal("500"),
                PaymentMethod.CASH, null, "second");

        assertEquals(2, service.history(manager, reservation.id()).size());
    }

    @Test
    void recordingRequiresPermission() {
        User deactivated = new User(3, "old", "Old", Role.FRONT_DESK, false,
                LocalDateTime.now(), null);
        assertThrows(AccessDeniedException.class, () -> service.record(deactivated,
                reservation.id(), new BigDecimal("100"), PaymentMethod.CASH, null, null));
    }
}
