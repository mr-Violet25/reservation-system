package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.User;
import com.sergis.resort.service.ReservationListItem;

import java.time.LocalDateTime;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.Timer;

/**
 * Background poller that watches the shared MySQL database for online reservations and
 * waiting chat conversations, then notifies the UI. Everything runs on localhost — no
 * Socket.io client needed in the desktop app, just the same database the portal writes to.
 */
public final class OnlinePoller {

    private static final Logger LOG = Logger.getLogger(OnlinePoller.class.getName());
    private static final int POLL_INTERVAL_MS = 5_000;
    /** Online bookings this recent count as unread when the app first starts. */
    private static final int RECENT_MINUTES = 10;

    private final Services services;
    private final User actor;
    private final IntConsumer onNewOnlineReservations;
    private final Runnable onNewChatMessage;

    private LocalDateTime lastOnlineCheck;
    private LocalDateTime lastChatCheck;
    private Timer timer;
    private boolean chatInitialized;

    public OnlinePoller(Services services, User actor,
                        IntConsumer onNewOnlineReservations,
                        Runnable onNewChatMessage) {
        this.services = services;
        this.actor = actor;
        this.onNewOnlineReservations = onNewOnlineReservations;
        this.onNewChatMessage = onNewChatMessage;
    }

    /** Starts polling every five seconds. Safe to call once from the EDT. */
    public void start() {
        if (timer != null) {
            return;
        }
        timer = new Timer(POLL_INTERVAL_MS, e -> poll());
        timer.setRepeats(true);
        timer.start();
    }

    /** Stops the poller. */
    public void stop() {
        if (timer != null) {
            timer.stop();
            timer = null;
        }
    }

    private void poll() {
        if (onNewOnlineReservations != null) {
            checkOnlineReservations();
        }
        if (onNewChatMessage != null) {
            checkChatActivity();
        }
    }

    private void checkOnlineReservations() {
        Async.runQuietly(() -> {
            boolean firstCheck = lastOnlineCheck == null;
            List<ReservationListItem> found = services.reservations().onlineSince(actor, lastOnlineCheck);
            if (!firstCheck) {
                return found.size();
            }
            // The first check returns every online booking ever made. Only the very recent
            // ones are unread, so signing in shortly after a portal booking still flags it
            // instead of staying silent until the next poll.
            LocalDateTime cutoff = LocalDateTime.now().minusMinutes(RECENT_MINUTES);
            return (int) found.stream().filter(row -> row.createdAt() != null
                    && row.createdAt().isAfter(cutoff)).count();
        }, newCount -> {
            lastOnlineCheck = LocalDateTime.now();
            if (newCount > 0) {
                onNewOnlineReservations.accept(newCount);
            }
        }, error -> LOG.log(Level.WARNING, "Online reservation poll failed", error));
    }

    private void checkChatActivity() {
        Async.runQuietly(() -> {
            LocalDateTime since = lastChatCheck;
            LocalDateTime latest = services.chat().lastChatActivity(actor);
            return latest;
        }, latest -> {
            // This check has its own flag: sharing one with the reservation poll meant
            // whichever callback ran first blocked the other's watermark forever, so
            // new chat activity never notified the desktop.
            if (chatInitialized && latest != null && lastChatCheck != null
                    && latest.isAfter(lastChatCheck)) {
                lastChatCheck = latest;
                onNewChatMessage.run();
            }
            if (!chatInitialized) {
                lastChatCheck = latest;
                chatInitialized = true;
            }
        }, error -> LOG.log(Level.WARNING, "Chat activity poll failed", error));
    }
}
