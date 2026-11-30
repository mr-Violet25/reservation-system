package com.sergis.resort.ui;

import com.sergis.resort.Services;
import com.sergis.resort.model.User;
import com.sergis.resort.service.ReservationListItem;

import java.time.LocalDateTime;
import java.util.List;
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
    private static final int POLL_INTERVAL_MS = 30_000;

    private final Services services;
    private final User actor;
    private final Runnable onNewOnlineReservation;
    private final Runnable onNewChatMessage;

    private LocalDateTime lastOnlineCheck;
    private LocalDateTime lastChatCheck;
    private Timer timer;
    private boolean initialized;

    public OnlinePoller(Services services, User actor,
                        Runnable onNewOnlineReservation,
                        Runnable onNewChatMessage) {
        this.services = services;
        this.actor = actor;
        this.onNewOnlineReservation = onNewOnlineReservation;
        this.onNewChatMessage = onNewChatMessage;
    }

    /** Starts polling every 30 seconds. Safe to call once from the EDT. */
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
        checkOnlineReservations();
        checkChatActivity();
    }

    private void checkOnlineReservations() {
        Async.runQuietly(() -> {
            LocalDateTime since = lastOnlineCheck;
            List<ReservationListItem> found = services.reservations().onlineSince(actor, since);
            return found;
        }, found -> {
            if (initialized && !found.isEmpty()) {
                lastOnlineCheck = LocalDateTime.now();
                onNewOnlineReservation.run();
            }
            if (!initialized) {
                lastOnlineCheck = LocalDateTime.now();
                initialized = true;
            }
        }, error -> LOG.log(Level.WARNING, "Online reservation poll failed", error));
    }

    private void checkChatActivity() {
        Async.runQuietly(() -> {
            LocalDateTime since = lastChatCheck;
            LocalDateTime latest = services.chat().lastChatActivity(actor);
            return latest;
        }, latest -> {
            if (initialized && latest != null && lastChatCheck != null
                    && latest.isAfter(lastChatCheck)) {
                lastChatCheck = latest;
                onNewChatMessage.run();
            }
            if (!initialized && latest != null) {
                lastChatCheck = latest;
                initialized = true;
            }
        }, error -> LOG.log(Level.WARNING, "Chat activity poll failed", error));
    }
}
