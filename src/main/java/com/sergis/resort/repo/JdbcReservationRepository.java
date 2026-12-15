package com.sergis.resort.repo;

import com.sergis.resort.model.PaymentMethod;
import com.sergis.resort.model.Reservation;
import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.service.PaymentMethodTotal;
import com.sergis.resort.service.ReportTotals;
import com.sergis.resort.service.ReservationDraft;
import com.sergis.resort.service.ReservationExportRow;
import com.sergis.resort.service.ReservationListItem;
import com.sergis.resort.service.ReservationRepository;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** JDBC implementation of {@link ReservationRepository}. */
public final class JdbcReservationRepository implements ReservationRepository {

    private static final String COLUMNS = "id, guest_id, room_id, check_in, check_out, "
            + "check_in_time, check_out_time, num_guests, "
            + "subtotal, discount_percent, service_charge, tax_amount, total, status, notes, "
            + "packages, created_by, created_at";
    private static final String BLOCKING = "status IN ('PENDING','CONFIRMED','CHECKED_IN')";
    private static final String LIST_SELECT = "SELECT res.id, g.full_name AS guest_name, "
            + "r.name AS room_name, res.check_in, res.check_out, "
            + "res.check_in_time, res.check_out_time, res.num_guests, "
            + "res.subtotal, res.service_charge, res.tax_amount, res.total, "
            + "res.status, COALESCE(p.paid, 0) AS paid, res.booking_source, res.created_at, "
            + "res.booking_reference, "
            + "CASE WHEN EXISTS (SELECT 1 FROM payments ip WHERE ip.reservation_id = res.id "
            + "AND ip.installment_type = 'INSTALLMENT') THEN 1 ELSE 0 END AS installment "
            + "FROM reservations res "
            + "JOIN guests g ON g.id = res.guest_id "
            + "JOIN rooms r ON r.id = res.room_id "
            + "LEFT JOIN (SELECT reservation_id, SUM(amount) AS paid FROM payments "
            + "GROUP BY reservation_id) p ON p.reservation_id = res.id";

    private final Database database;

    public JdbcReservationRepository(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public Optional<Reservation> findById(int id) {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT " + COLUMNS + " FROM reservations WHERE id = ?")) {
                statement.setInt(1, id);
                try (ResultSet rs = statement.executeQuery()) {
                    return rs.next() ? Optional.of(toReservation(rs)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public boolean overlaps(int roomId, LocalDate checkIn, LocalDate checkOut,
                            Integer exceptReservationId) {
        return overlapCount(roomId, checkIn, checkOut, exceptReservationId, false) > 0;
    }

    @Override
    public boolean overlapsLocking(int roomId, LocalDate checkIn, LocalDate checkOut,
                                   Integer exceptReservationId) {
        return overlapCount(roomId, checkIn, checkOut, exceptReservationId, true) > 0;
    }

    @Override
    public boolean overlapsAt(int roomId, LocalDateTime checkIn, LocalDateTime checkOut,
                              Integer exceptReservationId) {
        return overlapInstantCount(roomId, checkIn, checkOut, exceptReservationId, false) > 0;
    }

    @Override
    public boolean overlapsLockingAt(int roomId, LocalDateTime checkIn, LocalDateTime checkOut,
                                     Integer exceptReservationId) {
        return overlapInstantCount(roomId, checkIn, checkOut, exceptReservationId, true) > 0;
    }

    private int overlapInstantCount(int roomId, LocalDateTime checkIn, LocalDateTime checkOut,
                                    Integer exceptReservationId, boolean locking) {
        // Compare the full stay instants: a 12:00 checkout and a 14:00 check-in on the
        // same date do not overlap, but 14:00 and 15:00 do.
        String sql = "SELECT COUNT(*) FROM reservations "
                + "WHERE room_id = ? AND " + BLOCKING
                + " AND TIMESTAMP(check_in, check_in_time) < ?"
                + " AND ? < TIMESTAMP(check_out, check_out_time)"
                + (exceptReservationId == null ? "" : " AND id <> ?")
                + (locking ? " FOR UPDATE" : "");

        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setInt(1, roomId);
                statement.setTimestamp(2, Timestamp.valueOf(checkOut));
                statement.setTimestamp(3, Timestamp.valueOf(checkIn));
                if (exceptReservationId != null) {
                    statement.setInt(4, exceptReservationId);
                }
                try (ResultSet rs = statement.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        });
    }

    private int overlapCount(int roomId, LocalDate checkIn, LocalDate checkOut,
                             Integer exceptReservationId, boolean locking) {
        // Half-open comparison: touching stays (aOut == bIn) do not overlap.
        String sql = "SELECT COUNT(*) FROM reservations "
                + "WHERE room_id = ? AND " + BLOCKING + " AND check_in < ? AND ? < check_out"
                + (exceptReservationId == null ? "" : " AND id <> ?")
                + (locking ? " FOR UPDATE" : "");

        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setInt(1, roomId);
                statement.setDate(2, Date.valueOf(checkOut));
                statement.setDate(3, Date.valueOf(checkIn));
                if (exceptReservationId != null) {
                    statement.setInt(4, exceptReservationId);
                }
                try (ResultSet rs = statement.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        });
    }

    @Override
    public boolean hasBlockingReservationsFrom(int roomId, LocalDate from) {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT COUNT(*) FROM reservations WHERE room_id = ? AND " + BLOCKING
                            + " AND check_out > ?")) {
                statement.setInt(1, roomId);
                statement.setDate(2, Date.valueOf(from));
                try (ResultSet rs = statement.executeQuery()) {
                    rs.next();
                    return rs.getInt(1) > 0;
                }
            }
        });
    }

    @Override
    public int insert(ReservationDraft draft) {
        return database.withConnection(connection -> {
            // The reference is unique; a collision is astronomically unlikely but retry
            // rather than fail a booking because two codes happened to match.
            for (int attempt = 0; attempt < 5; attempt++) {
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO reservations (guest_id, room_id, check_in, check_out, "
                                + "check_in_time, check_out_time, num_guests, "
                                + "subtotal, discount_percent, service_charge, tax_amount, total, "
                                + "status, notes, packages, created_by, booking_reference) "
                                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'CONFIRMED', ?, ?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    statement.setInt(1, draft.guestId());
                    statement.setInt(2, draft.roomId());
                    statement.setDate(3, Date.valueOf(draft.checkIn()));
                    statement.setDate(4, Date.valueOf(draft.checkOut()));
                    statement.setObject(5, draft.checkInTime());
                    statement.setObject(6, draft.checkOutTime());
                    statement.setInt(7, draft.numGuests());
                    statement.setBigDecimal(8, draft.subtotal());
                    statement.setBigDecimal(9, draft.discountPercent());
                    statement.setBigDecimal(10, draft.serviceCharge());
                    statement.setBigDecimal(11, draft.taxAmount());
                    statement.setBigDecimal(12, draft.total());
                    statement.setString(13, draft.notes());
                    statement.setString(14, draft.packages());
                    statement.setInt(15, draft.createdBy());
                    statement.setString(16, BookingReferences.next());
                    statement.executeUpdate();
                    try (ResultSet keys = statement.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new DataAccessException(
                                    "The database did not return an id for the reservation", null);
                        }
                        return keys.getInt(1);
                    }
                } catch (SQLException e) {
                    if (e.getErrorCode() == 1062 && attempt < 4) {
                        continue;
                    }
                    throw e;
                }
            }
            throw new DataAccessException("Could not allocate a booking reference", null);
        });
    }

    @Override
    public void update(Reservation reservation) {
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE reservations SET room_id = ?, check_in = ?, check_out = ?, "
                            + "check_in_time = ?, check_out_time = ?, num_guests = ?, "
                            + "subtotal = ?, discount_percent = ?, service_charge = ?, tax_amount = ?, "
                            + "total = ?, notes = ?, packages = ? WHERE id = ?")) {
                statement.setInt(1, reservation.roomId());
                statement.setDate(2, Date.valueOf(reservation.checkIn()));
                statement.setDate(3, Date.valueOf(reservation.checkOut()));
                statement.setObject(4, reservation.checkInTime());
                statement.setObject(5, reservation.checkOutTime());
                statement.setInt(6, reservation.numGuests());
                statement.setBigDecimal(7, reservation.subtotal());
                statement.setBigDecimal(8, reservation.discountPercent());
                statement.setBigDecimal(9, reservation.serviceCharge());
                statement.setBigDecimal(10, reservation.taxAmount());
                statement.setBigDecimal(11, reservation.total());
                statement.setString(12, reservation.notes());
                statement.setString(13, reservation.packages());
                statement.setInt(14, reservation.id());
                statement.executeUpdate();
                return null;
            }
        });
    }

    @Override
    public int updateStatus(int id, ReservationStatus expected, ReservationStatus next) {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE reservations SET status = ? WHERE id = ? AND status = ?")) {
                statement.setString(1, next.name());
                statement.setInt(2, id);
                statement.setString(3, expected.name());
                return statement.executeUpdate();
            }
        });
    }

    @Override
    public List<ReservationListItem> search(String text, ReservationStatus status,
                                            LocalDate from, LocalDate to) {
        StringBuilder sql = new StringBuilder(LIST_SELECT).append(" WHERE 1 = 1");
        List<Object> parameters = new ArrayList<>();

        if (text != null && !text.isBlank()) {
            String like = "%" + text.trim() + "%";
            sql.append(" AND (g.full_name LIKE ? OR r.name LIKE ? OR CAST(res.id AS CHAR) LIKE ?)");
            parameters.add(like);
            parameters.add(like);
            parameters.add(like);
        }
        if (status != null) {
            sql.append(" AND res.status = ?");
            parameters.add(status.name());
        }
        if (from != null) {
            sql.append(" AND res.check_out > ?");
            parameters.add(Date.valueOf(from));
        }
        if (to != null) {
            sql.append(" AND res.check_in < ?");
            parameters.add(Date.valueOf(to));
        }
        sql.append(" ORDER BY res.created_at DESC, res.id DESC");
        return queryList(sql.toString(), parameters);
    }

    @Override
    public List<ReservationListItem> forGuest(int guestId) {
        return queryList(LIST_SELECT + " WHERE res.guest_id = ?"
                + " ORDER BY res.check_in DESC, res.id DESC", List.of(guestId));
    }

    @Override
    public List<ReservationListItem> arrivalsOn(LocalDate date) {
        return queryList(LIST_SELECT + " WHERE res.check_in = ? AND res.status = 'CONFIRMED'"
                        + " ORDER BY res.check_in_time, r.name",
                List.of(Date.valueOf(date)));
    }

    @Override
    public List<ReservationListItem> departuresOn(LocalDate date) {
        return queryList(LIST_SELECT + " WHERE res.check_out = ? AND res.status = 'CHECKED_IN'"
                        + " ORDER BY res.check_out_time, r.name",
                List.of(Date.valueOf(date)));
    }

    @Override
    public List<ReservationListItem> inHouse() {
        return queryList(LIST_SELECT + " WHERE res.status = 'CHECKED_IN'"
                + " ORDER BY res.check_out, r.name", List.of());
    }

    @Override
    public List<ReservationListItem> onlineSince(LocalDateTime since) {
        if (since == null) {
            // The poller's first check has no watermark yet; it ignores this result anyway.
            return queryList(LIST_SELECT + " WHERE res.booking_source = 'ONLINE'"
                    + " ORDER BY res.created_at DESC, res.id DESC", List.of());
        }
        return queryList(LIST_SELECT + " WHERE res.booking_source = 'ONLINE'"
                + " AND res.created_at > ? "
                + " ORDER BY res.created_at DESC, res.id DESC",
                List.of(Timestamp.valueOf(since)));
    }

    private List<ReservationListItem> queryList(String sql, List<Object> parameters) {
        List<ReservationListItem> result = new ArrayList<>();
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                for (int i = 0; i < parameters.size(); i++) {
                    statement.setObject(i + 1, parameters.get(i));
                }
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        result.add(new ReservationListItem(
                                rs.getInt("id"),
                                rs.getString("guest_name"),
                                rs.getString("room_name"),
                                rs.getDate("check_in").toLocalDate(),
                                rs.getDate("check_out").toLocalDate(),
                                rs.getObject("check_in_time", LocalTime.class),
                                rs.getObject("check_out_time", LocalTime.class),
                                rs.getInt("num_guests"),
                                rs.getBigDecimal("subtotal"),
                                rs.getBigDecimal("service_charge"),
                                rs.getBigDecimal("tax_amount"),
                                rs.getBigDecimal("total"),
                                rs.getBigDecimal("paid"),
                                ReservationStatus.valueOf(rs.getString("status")),
                                rs.getString("booking_source"),
                                toLocalDateTime(rs.getTimestamp("created_at")),
                                rs.getString("booking_reference"),
                                rs.getInt("installment") == 1));
                    }
                }
                return null;
            }
        });
        return result;
    }

    @Override
    public List<ReservationExportRow> exportRows(LocalDate from, LocalDate to) {
        String sql = "SELECT res.id, g.full_name AS guest_name, r.name AS room_name, res.check_in, "
                + "res.check_out, res.num_guests, res.subtotal, res.discount_percent, res.total, "
                + "res.status FROM reservations res "
                + "JOIN guests g ON g.id = res.guest_id "
                + "JOIN rooms r ON r.id = res.room_id "
                + "WHERE res.check_in < ? AND res.check_out > ? "
                + "ORDER BY res.check_in, res.id";

        List<ReservationExportRow> result = new ArrayList<>();
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setDate(1, Date.valueOf(to));
                statement.setDate(2, Date.valueOf(from));
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        result.add(new ReservationExportRow(
                                rs.getInt("id"),
                                rs.getString("guest_name"),
                                rs.getString("room_name"),
                                rs.getDate("check_in").toLocalDate(),
                                rs.getDate("check_out").toLocalDate(),
                                rs.getInt("num_guests"),
                                rs.getBigDecimal("subtotal"),
                                rs.getBigDecimal("discount_percent"),
                                rs.getBigDecimal("total"),
                                ReservationStatus.valueOf(rs.getString("status"))));
                    }
                }
                return null;
            }
        });
        return result;
    }

    @Override
    public int occupiedRoomNights(LocalDate from, LocalDate to) {
        String sql = "SELECT COALESCE(SUM(DATEDIFF(LEAST(check_out, ?), GREATEST(check_in, ?))), 0) "
                + "FROM reservations WHERE status <> 'CANCELLED' AND check_in < ? AND check_out > ?";
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setDate(1, Date.valueOf(to));
                statement.setDate(2, Date.valueOf(from));
                statement.setDate(3, Date.valueOf(to));
                statement.setDate(4, Date.valueOf(from));
                try (ResultSet rs = statement.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        });
    }

    @Override
    public Map<String, BigDecimal> revenueByRoomType(LocalDate from, LocalDate to) {
        String sql = "SELECT r.type, COALESCE(SUM(res.total), 0) AS revenue "
                + "FROM reservations res JOIN rooms r ON r.id = res.room_id "
                + "WHERE res.status <> 'CANCELLED' AND res.check_in < ? AND res.check_out > ? "
                + "GROUP BY r.type ORDER BY r.type";

        Map<String, BigDecimal> result = new LinkedHashMap<>();
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setDate(1, Date.valueOf(to));
                statement.setDate(2, Date.valueOf(from));
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        result.put(rs.getString("type"), rs.getBigDecimal("revenue"));
                    }
                }
                return null;
            }
        });
        return result;
    }

    @Override
    public Map<ReservationStatus, Integer> countsByStatus(LocalDate from, LocalDate to) {
        String sql = "SELECT status, COUNT(*) AS total FROM reservations "
                + "WHERE check_in < ? AND check_out > ? GROUP BY status";

        Map<ReservationStatus, Integer> result = new EnumMap<>(ReservationStatus.class);
        for (ReservationStatus status : ReservationStatus.values()) {
            result.put(status, 0);
        }
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setDate(1, Date.valueOf(to));
                statement.setDate(2, Date.valueOf(from));
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        result.put(ReservationStatus.valueOf(rs.getString("status")), rs.getInt("total"));
                    }
                }
                return null;
            }
        });
        return result;
    }

    @Override
    public ReportTotals totals(LocalDate from, LocalDate to) {
        String sql = "SELECT COALESCE(SUM(total - service_charge - tax_amount), 0) AS room_revenue, "
                + "COALESCE(SUM(service_charge), 0) AS service_charge, "
                + "COALESCE(SUM(tax_amount), 0) AS tax "
                + "FROM reservations WHERE status <> 'CANCELLED' AND check_in < ? AND check_out > ?";

        BigDecimal[] money = new BigDecimal[3];
        Map<String, BigDecimal> bySource = new LinkedHashMap<>();
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setDate(1, Date.valueOf(to));
                statement.setDate(2, Date.valueOf(from));
                try (ResultSet rs = statement.executeQuery()) {
                    rs.next();
                    money[0] = rs.getBigDecimal("room_revenue");
                    money[1] = rs.getBigDecimal("service_charge");
                    money[2] = rs.getBigDecimal("tax");
                }
            }
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT booking_source, COALESCE(SUM(total), 0) AS revenue FROM reservations "
                            + "WHERE status <> 'CANCELLED' AND check_in < ? AND check_out > ? "
                            + "GROUP BY booking_source ORDER BY booking_source")) {
                statement.setDate(1, Date.valueOf(to));
                statement.setDate(2, Date.valueOf(from));
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        bySource.put(rs.getString("booking_source"), rs.getBigDecimal("revenue"));
                    }
                }
            }
            return null;
        });
        return new ReportTotals(money[0], money[1], money[2], bySource);
    }

    @Override
    public List<PaymentMethodTotal> paymentsByMethod(LocalDate from, LocalDate to) {
        String sql = "SELECT method, "
                + "COALESCE(SUM(CASE WHEN amount > 0 THEN amount ELSE 0 END), 0) AS gross, "
                + "COALESCE(SUM(CASE WHEN amount < 0 THEN -amount ELSE 0 END), 0) AS refunds, "
                + "COALESCE(SUM(amount), 0) AS net, COUNT(*) AS entries "
                + "FROM payments WHERE paid_at >= ? AND paid_at < ? "
                + "GROUP BY method ORDER BY method";

        List<PaymentMethodTotal> result = new ArrayList<>();
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setDate(1, Date.valueOf(from));
                statement.setDate(2, Date.valueOf(to));
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        result.add(new PaymentMethodTotal(
                                PaymentMethod.valueOf(rs.getString("method")),
                                rs.getBigDecimal("gross"),
                                rs.getBigDecimal("refunds"),
                                rs.getBigDecimal("net"),
                                rs.getInt("entries")));
                    }
                }
                return null;
            }
        });
        return result;
    }

    private static LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private static Reservation toReservation(ResultSet rs) throws SQLException {
        Timestamp createdAt = rs.getTimestamp("created_at");
        return new Reservation(
                rs.getInt("id"),
                rs.getInt("guest_id"),
                rs.getInt("room_id"),
                rs.getDate("check_in").toLocalDate(),
                rs.getDate("check_out").toLocalDate(),
                rs.getObject("check_in_time", LocalTime.class),
                rs.getObject("check_out_time", LocalTime.class),
                rs.getInt("num_guests"),
                rs.getBigDecimal("subtotal"),
                rs.getBigDecimal("discount_percent"),
                rs.getBigDecimal("service_charge"),
                rs.getBigDecimal("tax_amount"),
                rs.getBigDecimal("total"),
                ReservationStatus.valueOf(rs.getString("status")),
                rs.getString("notes"),
                rs.getString("packages"),
                rs.getInt("created_by"),
                createdAt == null ? null : createdAt.toLocalDateTime());
    }
}
