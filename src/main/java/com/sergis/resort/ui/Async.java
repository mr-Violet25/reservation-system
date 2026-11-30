package com.sergis.resort.ui;

import javax.swing.SwingWorker;
import java.awt.Component;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/**
 * Runs database work off the event dispatch thread and hands the result back on it, keeping
 * the calling component disabled with a wait cursor while the work runs.
 */
public final class Async {

    private Async() {
    }

    public static <T> void run(Component busy, Callable<T> work, Consumer<T> onDone) {
        run(busy, work, onDone, error -> Ui.showError(busy, error));
    }

    /** Runs without touching a component's enabled state, for quick previews. */
    public static <T> void runQuietly(Callable<T> work, Consumer<T> onDone,
                                      Consumer<Throwable> onError) {
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return work.call();
            }

            @Override
            protected void done() {
                try {
                    onDone.accept(get());
                } catch (CancellationException ignored) {
                    // Nothing to show.
                } catch (ExecutionException e) {
                    onError.accept(e.getCause() == null ? e : e.getCause());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    public static <T> void run(Component busy, Callable<T> work, Consumer<T> onDone,
                               Consumer<Throwable> onError) {
        Ui.setWaiting(busy, true);
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return work.call();
            }

            @Override
            protected void done() {
                Ui.setWaiting(busy, false);
                try {
                    onDone.accept(get());
                } catch (CancellationException ignored) {
                    // The screen was closed; nothing to show.
                } catch (ExecutionException e) {
                    onError.accept(e.getCause() == null ? e : e.getCause());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }
}
