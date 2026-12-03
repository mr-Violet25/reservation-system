package com.sergis.resort.service;

import com.sergis.resort.model.Permission;
import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.model.User;
import com.sergis.resort.security.Authz;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Occupancy, revenue and reservation counts for a date range, plus CSV export of the
 * reservations in that range.
 *
 * <p>Occupancy is occupied room-nights divided by available room-nights, where available is
 * every active room multiplied by the nights in the range. ADR and RevPAR use room revenue
 * (after discount, before service charge and tax), so taxes never inflate them.
 */
public final class ReportService {

    private static final String[] CSV_HEADER = {
            "Reservation #", "Guest", "Room", "Check-in", "Check-out", "Guests",
            "Subtotal", "Discount %", "Total", "Status"
    };

    private final RoomRepository rooms;
    private final ReservationRepository reservations;

    public ReportService(RoomRepository rooms, ReservationRepository reservations) {
        this.rooms = Objects.requireNonNull(rooms, "rooms");
        this.reservations = Objects.requireNonNull(reservations, "reservations");
    }

    public ReportSummary generate(User actor, LocalDate from, LocalDate to)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.VIEW_REPORTS);
        validateRange(from, to);

        long nights = ChronoUnit.DAYS.between(from, to);
        int activeRooms = rooms.countActive();
        long availableRoomNights = (long) activeRooms * nights;
        int occupied = reservations.occupiedRoomNights(from, to);

        BigDecimal occupancy = availableRoomNights == 0
                ? BigDecimal.ZERO.setScale(1)
                : BigDecimal.valueOf(occupied)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(availableRoomNights), 1, RoundingMode.HALF_UP);

        ReportTotals totals = reservations.totals(from, to);
        BigDecimal roomRevenue = scale(totals.netRoomRevenue());
        BigDecimal adr = occupied == 0 ? scale(BigDecimal.ZERO)
                : roomRevenue.divide(BigDecimal.valueOf(occupied), 2, RoundingMode.HALF_UP);
        BigDecimal revpar = availableRoomNights == 0 ? scale(BigDecimal.ZERO)
                : roomRevenue.divide(BigDecimal.valueOf(availableRoomNights), 2, RoundingMode.HALF_UP);

        Map<ReservationStatus, Integer> counts = reservations.countsByStatus(from, to);
        int total = counts.values().stream().mapToInt(Integer::intValue).sum();
        int cancellations = counts.getOrDefault(ReservationStatus.CANCELLED, 0);

        return new ReportSummary(occupancy, adr, revpar, occupied, roomRevenue,
                scale(totals.serviceChargeCollected()), scale(totals.taxCollected()),
                reservations.revenueByRoomType(from, to),
                totals.revenueBySource() == null ? Map.of() : totals.revenueBySource(),
                counts, cancellations, total);
    }

    /**
     * Cashier reconciliation for a day. {@code from} is the business day; the next day is
     * exclusive, so a payment at 23:59 belongs to this report and one at 00:01 does not.
     */
    public CashReport cashReport(User actor, LocalDate day)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.VIEW_REPORTS);
        if (day == null) {
            throw new BookingException("Choose the day to reconcile.");
        }
        List<PaymentMethodTotal> totals = reservations.paymentsByMethod(day, day.plusDays(1));

        BigDecimal gross = scale(BigDecimal.ZERO);
        BigDecimal refunds = scale(BigDecimal.ZERO);
        BigDecimal net = scale(BigDecimal.ZERO);
        int count = 0;
        Map<com.sergis.resort.model.PaymentMethod, BigDecimal> netByMethod =
                new LinkedHashMap<>();
        Map<com.sergis.resort.model.PaymentMethod, BigDecimal> grossByMethod =
                new LinkedHashMap<>();
        for (PaymentMethodTotal total : totals) {
            gross = gross.add(total.gross());
            refunds = refunds.add(total.refunds());
            net = net.add(total.net());
            count += total.count();
            netByMethod.put(total.method(), scale(total.net()));
            grossByMethod.put(total.method(), scale(total.gross()));
        }
        return new CashReport(gross, refunds, net, netByMethod, grossByMethod, count);
    }

    /**
     * Writes the reservations starting in the range to {@code target} as UTF-8 CSV with a BOM,
     * so Excel opens the peso amounts and accents correctly.
     */
    public void exportCsv(User actor, LocalDate from, LocalDate to, Path target)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.EXPORT_DATA);
        validateRange(from, to);

        List<ReservationExportRow> rows = reservations.exportRows(from, to);
        try (BufferedWriter writer = Files.newBufferedWriter(target, StandardCharsets.UTF_8)) {
            writer.write('\uFEFF');
            writer.write(String.join(",", CSV_HEADER));
            writer.newLine();
            for (ReservationExportRow row : rows) {
                writer.write(String.join(",",
                        Integer.toString(row.id()),
                        csv(row.guestName()),
                        csv(row.roomName()),
                        row.checkIn().toString(),
                        row.checkOut().toString(),
                        Integer.toString(row.numGuests()),
                        row.subtotal().toPlainString(),
                        row.discountPercent().toPlainString(),
                        row.total().toPlainString(),
                        row.status().name()));
                writer.newLine();
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not write " + target, e);
        }
    }

    private static BigDecimal scale(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private static void validateRange(LocalDate from, LocalDate to) throws BookingException {
        if (from == null || to == null) {
            throw new BookingException("Choose a start and end date for the report.");
        }
        if (!to.isAfter(from)) {
            throw new BookingException("The report end date must be after the start date.");
        }
    }

    /** Wraps a value in quotes when it contains a comma, quote or newline. */
    private static String csv(String value) {
        String safe = value == null ? "" : value;
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r")) {
            return '"' + safe.replace("\"", "\"\"") + '"';
        }
        return safe;
    }

}
