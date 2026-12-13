package com.sergis.resort.service;

import com.sergis.resort.model.Reservation;
import com.sergis.resort.model.ReservationStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Persistence and overlap queries for reservations. */
public interface ReservationRepository {

    Optional<Reservation> findById(int id);

    /**
     * True when a blocking reservation (CONFIRMED or CHECKED_IN) for the room overlaps the
     * half-open range. Back-to-back stays that merely share a checkout/check-in day do not
     * overlap.
     *
     * @param exceptReservationId the reservation being edited, excluded from the check
     */
    boolean overlaps(int roomId, LocalDate checkIn, LocalDate checkOut, Integer exceptReservationId);

    /**
     * Same test as {@link #overlaps}, as a locking read. Inside a booking transaction this
     * sees the latest committed rows instead of the transaction's earlier snapshot, which is
     * what makes the re-check after {@code RoomRepository.lock} trustworthy.
     */
    boolean overlapsLocking(int roomId, LocalDate checkIn, LocalDate checkOut,
                            Integer exceptReservationId);

    /**
     * True when a blocking reservation overlaps the exact instants. Two stays that
     * merely share a date are compatible when the earlier one checks out before the
     * later one checks in.
     */
    boolean overlapsAt(int roomId, LocalDateTime checkIn, LocalDateTime checkOut,
                       Integer exceptReservationId);

    /** Same instant test as {@link #overlapsAt}, as a locking read. */
    boolean overlapsLockingAt(int roomId, LocalDateTime checkIn, LocalDateTime checkOut,
                              Integer exceptReservationId);

    /** True when the room has any blocking stay starting on or after {@code from}. */
    boolean hasBlockingReservationsFrom(int roomId, LocalDate from);

    int insert(ReservationDraft draft);

    void update(Reservation reservation);

    /**
     * Applies a status change only if the row still holds {@code expected}.
     *
     * @return the number of rows changed: 0 means someone else changed it first
     */
    int updateStatus(int id, ReservationStatus expected, ReservationStatus next);

    /**
     * Table search. {@code text} matches guest name, room name or reservation number;
     * the other filters are optional and null means "any".
     */
    List<ReservationListItem> search(String text, ReservationStatus status,
                                     LocalDate from, LocalDate to);

    /** Every reservation for one guest, newest first. */
    List<ReservationListItem> forGuest(int guestId);

    /** Confirmed reservations whose check-in is exactly {@code date}. */
    List<ReservationListItem> arrivalsOn(LocalDate date);

    /** Checked-in reservations whose check-out is exactly {@code date}. */
    List<ReservationListItem> departuresOn(LocalDate date);

    /** Everyone currently in house, by check-out date. */
    List<ReservationListItem> inHouse();

    /** Online reservations created after {@code since}, newest first, for the poller. */
    List<ReservationListItem> onlineSince(java.time.LocalDateTime since);

    List<ReservationExportRow> exportRows(LocalDate from, LocalDate to);

    int occupiedRoomNights(LocalDate from, LocalDate to);

    Map<String, BigDecimal> revenueByRoomType(LocalDate from, LocalDate to);

    Map<ReservationStatus, Integer> countsByStatus(LocalDate from, LocalDate to);

    /** Room revenue, service charge, tax and revenue split by booking source. */
    ReportTotals totals(LocalDate from, LocalDate to);

    /** Payments and refunds in the period, grouped by method, for cash reconciliation. */
    List<PaymentMethodTotal> paymentsByMethod(LocalDate from, LocalDate to);
}
