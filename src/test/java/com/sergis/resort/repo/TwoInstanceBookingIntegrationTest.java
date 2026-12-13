package com.sergis.resort.repo;

import com.sergis.resort.Services;
import com.sergis.resort.model.Guest;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.Room;
import com.sergis.resort.model.User;
import com.sergis.resort.service.AccessDeniedException;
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
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The manual checklist's "book the same room from two app instances" test, automated:
 * two independent connection pools (as two copies of the app would have), two services,
 * two threads meeting at a barrier, one room and one pair of dates.
 *
 * <p>Opt-in: {@code ./mvnw test -Dintegration=true -Dtest=TwoInstanceBookingIntegrationTest}.
 * Skips when the developer database is unreachable and removes every row it creates.
 */
@EnabledIfSystemProperty(named = "integration", matches = "true")
class TwoInstanceBookingIntegrationTest {

    private static final String TEST_USER = "it_two_instances";
    private static final String TEST_GUEST = "IT Two Instances";

    private Database databaseA;
    private Database databaseB;
    private ReservationService serviceA;
    private ReservationService serviceB;
    private Guest guest;
    private Room room;
    private User actor;

    @BeforeEach
    void setUp() {
        try {
            databaseA = new Database();
            databaseB = new Database();
            room = new JdbcRoomRepository(databaseA).findActive().get(0);
        } catch (RuntimeException e) {
            closeQuietly(databaseA);
            closeQuietly(databaseB);
            Assumptions.assumeTrue(false,
                    "Developer database is not available (" + e.getMessage() + "); skipping");
            return;
        }

        removeTestRows();

        Services servicesA = Services.wire(databaseA, Clock.systemDefaultZone());
        Services servicesB = Services.wire(databaseB, Clock.systemDefaultZone());
        serviceA = servicesA.reservations();
        serviceB = servicesB.reservations();

        // The actor is built directly, so the test does not depend on a password.
        JdbcUserRepository users = new JdbcUserRepository(databaseA);
        actor = users.findById(users.insert(TEST_USER, "Integration Test", "unused-hash", Role.MANAGER))
                .orElseThrow();
        JdbcGuestRepository guests = new JdbcGuestRepository(databaseA);
        guest = guests.findById(guests.insert(TEST_GUEST, null, null, null)).orElseThrow();
    }

    @AfterEach
    void cleanUp() {
        if (databaseA == null) {
            return;
        }
        try {
            removeTestRows();
        } finally {
            closeQuietly(databaseA);
            closeQuietly(databaseB);
        }
    }

    @Test
    void twoInstancesBookingAtOnceLeaveExactlyOneWinner() throws Exception {
        LocalDate checkIn = LocalDate.now().plusDays(210);
        LocalDate checkOut = checkIn.plusDays(2);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CyclicBarrier barrier = new CyclicBarrier(2);
        try {
            Callable<Boolean> fromA = attempt(serviceA, barrier, checkIn, checkOut);
            Callable<Boolean> fromB = attempt(serviceB, barrier, checkIn, checkOut);
            Future<Boolean> a = pool.submit(fromA);
            Future<Boolean> b = pool.submit(fromB);

            int winners = (a.get() ? 1 : 0) + (b.get() ? 1 : 0);
            assertEquals(1, winners, "exactly one instance must win the booking");
            assertEquals(1, countBookings(), "only one row may be stored");

            // Both pools must still work afterwards: a rolled-back conflict must return its
            // connection and must not poison the loser's pool. Search for this test's guest,
            // not every reservation, so real data in the developer database does not matter.
            assertEquals(1, serviceA.search(actor, TEST_GUEST, null, null, null).size());
            assertEquals(1, serviceB.search(actor, TEST_GUEST, null, null, null).size());
        } finally {
            pool.shutdownNow();
        }
    }

    private Callable<Boolean> attempt(ReservationService service, CyclicBarrier barrier,
                                      LocalDate checkIn, LocalDate checkOut) {
        return () -> {
            barrier.await();
            try {
                service.create(actor, guest.id(), room.id(), checkIn, java.time.LocalTime.of(14, 0),
                        checkOut, java.time.LocalTime.of(12, 0), 2, null,
                        "two-instance race", null);
                return true;
            } catch (BookingException | AccessDeniedException expected) {
                assertTrue(expected.getMessage().contains("already booked"),
                        "unexpected failure: " + expected.getMessage());
                return false;
            }
        };
    }

    private int countBookings() {
        return databaseA.withConnection(connection -> {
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

    private void removeTestRows() {
        databaseA.withConnection(connection -> {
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

    private static void closeQuietly(Database database) {
        if (database != null) {
            try {
                database.close();
            } catch (RuntimeException ignored) {
                // Nothing useful to do while cleaning up.
            }
        }
    }
}
