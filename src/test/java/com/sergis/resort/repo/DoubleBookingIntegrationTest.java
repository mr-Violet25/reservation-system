package com.sergis.resort.repo;

import com.sergis.resort.model.Guest;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.Room;
import com.sergis.resort.model.User;
import com.sergis.resort.service.AccessDeniedException;
import com.sergis.resort.service.AuditService;
import com.sergis.resort.service.BookingException;
import com.sergis.resort.service.ReservationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Proves the booking transaction against a real MySQL/MariaDB server: two front-desk
 * machines booking the same room and dates at the same instant, exactly one wins.
 *
 * <p>Opt-in, so a normal {@code mvn test} never needs a database:
 * {@code ./mvnw test -Dintegration=true -Dtest=DoubleBookingIntegrationTest}.
 * When the developer database is unreachable the test skips with a message instead of
 * failing, and every row it creates is removed afterwards.
 */
@EnabledIfSystemProperty(named = "integration", matches = "true")
class DoubleBookingIntegrationTest {

    private static final String TEST_USER = "it_double_booking";
    private static final String TEST_GUEST = "IT Double Booking";

    private Database database;
    private JdbcGuestRepository guests;
    private JdbcUserRepository users;
    private JdbcReservationRepository reservations;
    private ReservationService service;
    private Guest guest;
    private Room room;
    private User actor;
    private LocalDate checkIn;
    private LocalDate checkOut;

    @BeforeEach
    void setUp() {
        try {
            database = new Database();
            // Fails fast when the server or the V1 schema is missing.
            room = new JdbcRoomRepository(database).findActive().get(0);
        } catch (RuntimeException e) {
            if (database != null) {
                database.close();
            }
            Assumptions.assumeTrue(false,
                    "Developer database is not available (" + e.getMessage() + "); skipping");
            return;
        }

        removeTestRows();

        guests = new JdbcGuestRepository(database);
        users = new JdbcUserRepository(database);
        reservations = new JdbcReservationRepository(database);
        JdbcPaymentRepository payments = new JdbcPaymentRepository(database);
        AuditService audit = new AuditService(new JdbcAuditRepository(database));

        service = new ReservationService(new JdbcRoomRepository(database), guests, reservations,
                payments, new JdbcSettingsRepository(database),
                new JdbcRoomBlockRepository(database), new JdbcRateRuleRepository(database),
                audit, new JdbcTransactionRunner(database), Clock.systemDefaultZone(),
                new com.sergis.resort.repo.JdbcHousekeepingRepository(database));

        actor = users.findById(users.insert(TEST_USER, "Integration Test", "unused-hash", Role.MANAGER))
                .orElseThrow();
        guest = guests.findById(guests.insert(TEST_GUEST, null, null, null)).orElseThrow();
        // Far enough away that real demo data is untouched.
        checkIn = LocalDate.now().plusDays(200);
        checkOut = checkIn.plusDays(2);
    }

    @AfterEach
    void cleanUp() {
        if (database == null) {
            return;
        }
        try {
            removeTestRows();
        } finally {
            database.close();
        }
    }

    @Test
    void twoSimultaneousBookingsLeaveExactlyOneWinner() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Callable<Boolean> attempt = () -> {
                start.await();
                try {
                    service.create(actor, guest.id(), room.id(), checkIn, LocalTime.of(14, 0),
                            checkOut, LocalTime.of(12, 0), 2, null, "race", null);
                    return true;
                } catch (BookingException | AccessDeniedException expected) {
                    assertTrue(expected.getMessage().contains("already booked"),
                            "unexpected failure: " + expected.getMessage());
                    return false;
                }
            };
            Future<Boolean> first = pool.submit(attempt);
            Future<Boolean> second = pool.submit(attempt);

            start.countDown();
            int winners = (first.get() ? 1 : 0) + (second.get() ? 1 : 0);
            assertEquals(1, winners, "exactly one booking must succeed");
            assertEquals(1, countBookings(), "only one row may be stored");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void repeatedTransactionsDoNotExhaustThePool() throws Exception {
        // A pool of three would die by the fourth booking if a transaction forgot to return
        // its connection, which is exactly the bug this guards against.
        for (int i = 0; i < 8; i++) {
            LocalDate start = checkIn.plusDays(i * 5L);
            service.create(actor, guest.id(), room.id(), start, LocalTime.of(14, 0),
                    start.plusDays(2), LocalTime.of(12, 0), 2, null, null, null);
        }
        assertEquals(8, countBookings());
    }

    @Test
    void sameDayTurnoverComparesTheStoredTimes() throws Exception {
        service.create(actor, guest.id(), room.id(), checkIn, LocalTime.of(14, 0),
                checkIn.plusDays(2), LocalTime.of(15, 0), 2, null, null, null);

        // The room is still occupied at 14:00 on the departure day.
        assertThrows(BookingException.class, () -> service.create(actor, guest.id(), room.id(),
                checkIn.plusDays(2), LocalTime.of(14, 0), checkIn.plusDays(4),
                LocalTime.of(12, 0), 2, null, null, null));

        // A later arrival fits after the 15:00 checkout.
        service.create(actor, guest.id(), room.id(), checkIn.plusDays(2), LocalTime.of(16, 0),
                checkIn.plusDays(4), LocalTime.of(12, 0), 2, null, null, null);
        assertEquals(2, countBookings());
    }

    private int countBookings() {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT COUNT(*) FROM reservations WHERE guest_id = ?")) {
                statement.setInt(1, guest.id());
                try (var rs = statement.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        });
    }

    /** Deletes anything a previous run left behind, so a crashed run cannot break the next one. */
    private void removeTestRows() {
        database.withConnection(connection -> {
            execute(connection, "DELETE FROM payments WHERE reservation_id IN "
                    + "(SELECT id FROM reservations WHERE guest_id IN "
                    + "(SELECT id FROM guests WHERE full_name = ?))", TEST_GUEST);
            execute(connection, "DELETE FROM reservations WHERE guest_id IN "
                    + "(SELECT id FROM guests WHERE full_name = ?)", TEST_GUEST);
            execute(connection, "DELETE FROM audit_log WHERE username = ?", TEST_USER);
            execute(connection, "DELETE FROM guests WHERE full_name = ?", TEST_GUEST);
            execute(connection, "DELETE FROM users WHERE username = ?", TEST_USER);
            return null;
        });
    }

    private static void execute(Connection connection, String sql, String parameter) {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, parameter);
            statement.executeUpdate();
        } catch (java.sql.SQLException e) {
            throw new DataAccessException("Could not clean up integration test data", e);
        }
    }
}
