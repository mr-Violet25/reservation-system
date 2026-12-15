package com.sergis.resort.service;

import com.sergis.resort.model.Reservation;
import com.sergis.resort.model.ReservationStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** In-memory {@link ReservationRepository} with the same half-open overlap semantics as SQL. */
final class InMemoryReservationRepository implements ReservationRepository {

    private final Map<Integer, Reservation> reservations = new LinkedHashMap<>();
    private final Map<Integer, String> roomNames = new LinkedHashMap<>();
    private int nextId = 1;
    private boolean forceStatusConflict;

    void registerRoomName(int roomId, String name) {
        roomNames.put(roomId, name);
    }

    void forceStatusConflict(boolean force) {
        this.forceStatusConflict = force;
    }

    Reservation seed(int guestId, int roomId, LocalDate checkIn, LocalDate checkOut,
                     ReservationStatus status, BigDecimal subtotal, BigDecimal total) {
        int id = nextId++;
        Reservation reservation = new Reservation(id, guestId, roomId, checkIn, checkOut,
                LocalTime.of(14, 0), LocalTime.of(12, 0), 1,
                subtotal, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, total, status, null, null, 1,
                LocalDateTime.now());
        reservations.put(id, reservation);
        return reservation;
    }

    @Override
    public Optional<Reservation> findById(int id) {
        return Optional.ofNullable(reservations.get(id));
    }

    @Override
    public boolean overlaps(int roomId, LocalDate checkIn, LocalDate checkOut,
                            Integer exceptReservationId) {
        return reservations.values().stream()
                .filter(reservation -> reservation.roomId() == roomId)
                .filter(reservation -> reservation.status().blocksRoom())
                .filter(reservation -> exceptReservationId == null
                        || reservation.id() != exceptReservationId)
                .anyMatch(reservation -> reservation.checkIn().isBefore(checkOut)
                        && checkIn.isBefore(reservation.checkOut()));
    }

    @Override
    public boolean overlapsLocking(int roomId, LocalDate checkIn, LocalDate checkOut,
                                   Integer exceptReservationId) {
        return overlaps(roomId, checkIn, checkOut, exceptReservationId);
    }

    @Override
    public boolean overlapsAt(int roomId, LocalDateTime checkIn, LocalDateTime checkOut,
                              Integer exceptReservationId) {
        return reservations.values().stream()
                .filter(reservation -> reservation.roomId() == roomId)
                .filter(reservation -> reservation.status().blocksRoom())
                .filter(reservation -> exceptReservationId == null
                        || reservation.id() != exceptReservationId)
                .anyMatch(reservation -> reservation.checkInAt().isBefore(checkOut)
                        && checkIn.isBefore(reservation.checkOutAt()));
    }

    @Override
    public boolean overlapsLockingAt(int roomId, LocalDateTime checkIn, LocalDateTime checkOut,
                                     Integer exceptReservationId) {
        return overlapsAt(roomId, checkIn, checkOut, exceptReservationId);
    }

    @Override
    public boolean hasBlockingReservationsFrom(int roomId, LocalDate from) {
        return reservations.values().stream()
                .filter(reservation -> reservation.roomId() == roomId)
                .filter(reservation -> reservation.status().blocksRoom())
                .anyMatch(reservation -> reservation.checkOut().isAfter(from));
    }

    @Override
    public int insert(ReservationDraft draft) {
        int id = nextId++;
        reservations.put(id, new Reservation(id, draft.guestId(), draft.roomId(), draft.checkIn(),
                draft.checkOut(), draft.checkInTime(), draft.checkOutTime(), draft.numGuests(),
                draft.subtotal(), draft.discountPercent(),
                draft.serviceCharge(), draft.taxAmount(), draft.total(), ReservationStatus.CONFIRMED,
                draft.notes(), draft.packages(), draft.createdBy(), LocalDateTime.now()));
        return id;
    }

    @Override
    public void update(Reservation reservation) {
        reservations.put(reservation.id(), reservation);
    }

    @Override
    public int updateStatus(int id, ReservationStatus expected, ReservationStatus next) {
        if (forceStatusConflict) {
            return 0;
        }
        Reservation current = reservations.get(id);
        if (current == null || current.status() != expected) {
            return 0;
        }
        reservations.put(id, new Reservation(current.id(), current.guestId(), current.roomId(),
                current.checkIn(), current.checkOut(), current.checkInTime(), current.checkOutTime(),
                current.numGuests(), current.subtotal(),
                current.discountPercent(), current.serviceCharge(), current.taxAmount(),
                current.total(), next, current.notes(), current.packages(), current.createdBy(), current.createdAt()));
        return 1;
    }

    @Override
    public List<ReservationListItem> search(String text, ReservationStatus status,
                                            LocalDate from, LocalDate to) {
        String needle = text == null ? "" : text.toLowerCase(java.util.Locale.ROOT);
        List<ReservationListItem> rows = new ArrayList<>();
        reservations.values().stream()
                .filter(reservation -> status == null || reservation.status() == status)
                .filter(reservation -> from == null || reservation.checkOut().isAfter(from))
                .filter(reservation -> to == null || reservation.checkIn().isBefore(to))
                .filter(reservation -> needle.isEmpty()
                        || Integer.toString(reservation.id()).contains(needle)
                        || roomNames.getOrDefault(reservation.roomId(), "")
                                .toLowerCase(java.util.Locale.ROOT).contains(needle))
                .sorted((a, b) -> {
                    int byCreated = b.createdAt().compareTo(a.createdAt());
                    return byCreated != 0 ? byCreated : Integer.compare(b.id(), a.id());
                })
                .forEach(reservation -> rows.add(new ReservationListItem(
                        reservation.id(),
                        "Guest " + reservation.guestId(),
                        roomNames.getOrDefault(reservation.roomId(), "Room"),
                        reservation.checkIn(),
                        reservation.checkOut(),
                        reservation.checkInTime(),
                        reservation.checkOutTime(),
                        reservation.numGuests(),
                        reservation.subtotal(),
                        reservation.serviceCharge(),
                        reservation.taxAmount(),
                        reservation.total(),
                        BigDecimal.ZERO,
                        reservation.status(),
                        "FRONT_DESK",
                        reservation.createdAt(),
                        "SBR-TEST" + reservation.id(),
                        false)));
        return rows;
    }

    @Override
    public List<ReservationListItem> forGuest(int guestId) {
        List<ReservationListItem> items = new ArrayList<>(
                listItems(reservation -> reservation.guestId() == guestId));
        java.util.Collections.reverse(items);
        return items;
    }

    @Override
    public List<ReservationListItem> arrivalsOn(LocalDate date) {
        return listItems(reservation -> reservation.status() == ReservationStatus.CONFIRMED
                && reservation.checkIn().equals(date));
    }

    @Override
    public List<ReservationListItem> departuresOn(LocalDate date) {
        return listItems(reservation -> reservation.status() == ReservationStatus.CHECKED_IN
                && reservation.checkOut().equals(date));
    }

    @Override
    public List<ReservationListItem> inHouse() {
        return listItems(reservation -> reservation.status() == ReservationStatus.CHECKED_IN);
    }

    @Override
    public List<ReservationListItem> onlineSince(LocalDateTime since) {
        return List.of();
    }

    private List<ReservationListItem> listItems(
            java.util.function.Predicate<Reservation> filter) {
        List<ReservationListItem> rows = new ArrayList<>();
        reservations.values().stream().filter(filter)
                .sorted((a, b) -> a.checkIn().compareTo(b.checkIn()))
                .forEach(reservation -> rows.add(new ReservationListItem(
                        reservation.id(),
                        "Guest " + reservation.guestId(),
                        roomNames.getOrDefault(reservation.roomId(), "Room"),
                        reservation.checkIn(),
                        reservation.checkOut(),
                        reservation.checkInTime(),
                        reservation.checkOutTime(),
                        reservation.numGuests(),
                        reservation.subtotal(),
                        reservation.serviceCharge(),
                        reservation.taxAmount(),
                        reservation.total(),
                        BigDecimal.ZERO,
                        reservation.status(),
                        "FRONT_DESK",
                        reservation.createdAt(),
                        "SBR-TEST" + reservation.id(),
                        false)));
        return rows;
    }

    @Override
    public List<ReservationExportRow> exportRows(LocalDate from, LocalDate to) {
        List<ReservationExportRow> rows = new ArrayList<>();
        for (Reservation reservation : reservations.values()) {
            if (reservation.checkIn().isBefore(to) && reservation.checkOut().isAfter(from)) {
                rows.add(new ReservationExportRow(reservation.id(), "Guest " + reservation.guestId(),
                        roomNames.getOrDefault(reservation.roomId(), "Room"),
                        reservation.checkIn(), reservation.checkOut(), reservation.numGuests(),
                        reservation.subtotal(), reservation.discountPercent(), reservation.total(),
                        reservation.status()));
            }
        }
        return rows;
    }

    @Override
    public int occupiedRoomNights(LocalDate from, LocalDate to) {
        int nights = 0;
        for (Reservation reservation : reservations.values()) {
            if (reservation.status() == ReservationStatus.CANCELLED) {
                continue;
            }
            LocalDate start = reservation.checkIn().isAfter(from) ? reservation.checkIn() : from;
            LocalDate end = reservation.checkOut().isBefore(to) ? reservation.checkOut() : to;
            if (end.isAfter(start)) {
                nights += (int) java.time.temporal.ChronoUnit.DAYS.between(start, end);
            }
        }
        return nights;
    }

    @Override
    public Map<String, BigDecimal> revenueByRoomType(LocalDate from, LocalDate to) {
        return new LinkedHashMap<>();
    }

    @Override
    public ReportTotals totals(LocalDate from, LocalDate to) {
        BigDecimal roomRevenue = BigDecimal.ZERO;
        BigDecimal serviceCharge = BigDecimal.ZERO;
        BigDecimal tax = BigDecimal.ZERO;
        Map<String, BigDecimal> bySource = new LinkedHashMap<>();
        for (Reservation reservation : reservations.values()) {
            if (reservation.status() == ReservationStatus.CANCELLED) {
                continue;
            }
            if (!reservation.checkIn().isBefore(to) || !reservation.checkOut().isAfter(from)) {
                continue;
            }
            roomRevenue = roomRevenue.add(reservation.total()
                    .subtract(reservation.serviceCharge()).subtract(reservation.taxAmount()));
            serviceCharge = serviceCharge.add(reservation.serviceCharge());
            tax = tax.add(reservation.taxAmount());
            bySource.merge("FRONT_DESK", reservation.total(), BigDecimal::add);
        }
        return new ReportTotals(roomRevenue, serviceCharge, tax, bySource);
    }

    @Override
    public List<PaymentMethodTotal> paymentsByMethod(LocalDate from, LocalDate to) {
        return List.of();
    }

    @Override
    public Map<ReservationStatus, Integer> countsByStatus(LocalDate from, LocalDate to) {
        Map<ReservationStatus, Integer> counts = new EnumMap<>(ReservationStatus.class);
        for (ReservationStatus status : ReservationStatus.values()) {
            counts.put(status, 0);
        }
        for (Reservation reservation : reservations.values()) {
            if (reservation.checkIn().isBefore(to) && reservation.checkOut().isAfter(from)) {
                counts.merge(reservation.status(), 1, Integer::sum);
            }
        }
        return counts;
    }
}
