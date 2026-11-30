package com.sergis.resort;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.ConsoleHandler;
import java.util.logging.FileHandler;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/**
 * Central logging setup: console plus a rotating file under {@code logs/}.
 *
 * <p>Call {@link #install()} once at start-up, before anything else runs.
 * Passwords, password hashes and full guest records must never be logged;
 * log usernames and identifiers instead.
 */
public final class Logging {

    /** Files rotate at 5 MB, keeping 5 generations: app-0.log … app-4.log. */
    private static final int FILE_LIMIT_BYTES = 5 * 1024 * 1024;
    private static final int FILE_COUNT = 5;
    private static final Path LOG_DIR = Path.of("logs");
    private static final String FILE_PATTERN = LOG_DIR.resolve("app-%g.log").toString();

    private static boolean installed;

    private Logging() {
    }

    /** Installs the handlers. Safe to call more than once; later calls do nothing. */
    public static synchronized void install() {
        if (installed) {
            return;
        }

        try {
            Files.createDirectories(LOG_DIR);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not create the logs directory", e);
        }

        Logger root = Logger.getLogger("");
        for (Handler existing : root.getHandlers()) {
            root.removeHandler(existing);
        }

        ConsoleHandler console = new ConsoleHandler();
        console.setLevel(Level.INFO);
        console.setFormatter(new SimpleFormatter());
        root.addHandler(console);

        try {
            FileHandler file = new FileHandler(FILE_PATTERN, FILE_LIMIT_BYTES, FILE_COUNT, true);
            file.setLevel(Level.INFO);
            file.setFormatter(new SimpleFormatter());
            root.addHandler(file);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not open the log file " + FILE_PATTERN, e);
        }

        root.setLevel(Level.INFO);
        installed = true;
        Logger.getLogger(Logging.class.getName()).info("Logging started");
    }
}
