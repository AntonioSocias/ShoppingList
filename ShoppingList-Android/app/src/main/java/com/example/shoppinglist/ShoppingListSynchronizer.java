package com.example.shoppinglist;

import android.database.sqlite.SQLiteException;
import android.os.Handler;
import android.os.SystemClock;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Coordinates foreground requests on the main thread, with separate I/O and SQLite workers. */
final class ShoppingListSynchronizer {
    private static final Executor NETWORK = Executors.newSingleThreadExecutor();
    private static final long MIN_BACKOFF_MS = 1_000;
    private static final long MAX_BACKOFF_MS = 60_000;

    private final Handler handler;
    private final Executor storage;
    private final ShoppingListDatabase database;
    private final ShoppingListApi api;
    private final long pollMs;
    private final Runnable refresh;
    private final Consumer<Boolean> reportFailure;
    private final Consumer<SQLiteException> reportStorageError;
    private final Runnable tick = this::planRequest;

    private volatile boolean foreground;
    private volatile boolean closed;
    private volatile boolean networkAvailable;
    private boolean busy;
    private final RequestSchedule getSchedule = new RequestSchedule();
    private final RequestSchedule postSchedule = new RequestSchedule();

    ShoppingListSynchronizer(Handler handler, Executor storage, ShoppingListDatabase database,
            ShoppingListApi api, long pollMs, Runnable refresh, Consumer<Boolean> reportFailure,
            Consumer<SQLiteException> reportStorageError) {
        this.handler = handler;
        this.storage = storage;
        this.database = database;
        this.api = api;
        this.pollMs = pollMs;
        this.refresh = refresh;
        this.reportFailure = reportFailure;
        this.reportStorageError = reportStorageError;
    }

    void setForeground(boolean foreground) {
        this.foreground = foreground;
        if (foreground) {
            getSchedule.next = 0;
        }
        wake();
    }

    void networkChanged(boolean available, boolean reconnected) {
        networkAvailable = available;
        if (available && reconnected) {
            getSchedule.reconnect();
            postSchedule.reconnect();
        }
        wake();
    }

    void wake() {
        schedule(0);
    }

    void close() {
        closed = true;
        handler.removeCallbacks(tick);
    }

    private boolean isActive() {
        return foreground && networkAvailable && !closed;
    }

    private void schedule(long delay) {
        handler.removeCallbacks(tick);
        if (isActive() && !busy) {
            handler.postDelayed(tick, Math.max(0, delay));
        }
    }

    private void planRequest() {
        busy = true;
        storage.execute(() -> {
            try {
                boolean canSync = database.canSyncWith(api.serverOrigin());
                SyncOperation head = canSync ? database.readFirstOperation() : null;
                handler.post(() -> dispatch(canSync, head));
            } catch (SQLiteException e) {
                reportStorageError.accept(e);
                handler.post(() -> {
                    getSchedule.completed(false, pollMs);
                    postSchedule.completed(false, 0);
                    busy = false;
                    if (!closed) {
                        reportFailure.accept(true);
                        schedule(Math.min(getSchedule.next, postSchedule.next) - SystemClock.elapsedRealtime());
                    }
                });
            }
        });
    }

    private void dispatch(boolean canSync, SyncOperation head) {
        if (!isActive() || !canSync) {
            busy = false;
            return;
        }
        long now = SystemClock.elapsedRealtime();
        boolean canPost = head != null && head.rejectionStatus == null;
        if (now >= getSchedule.next) {
            send(null);
        } else if (canPost && now >= postSchedule.next) {
            send(head);
        } else {
            busy = false;
            long next = canPost ? Math.min(getSchedule.next, postSchedule.next) : getSchedule.next;
            schedule(next - now);
        }
    }

    private void send(SyncOperation operation) {
        NETWORK.execute(() -> {
            if (!isActive()) {
                handler.post(() -> {
                    busy = false;
                    wake();
                });
                return;
            }
            try {
                if (operation == null) {
                    ShoppingListSnapshot snapshot = api.getProducts();
                    save(null, () -> database.applySnapshot(api.serverOrigin(), snapshot));
                } else {
                    SyncResponse response = api.sync(operation);
                    save(operation, () -> database.applySyncResponse(api.serverOrigin(), response));
                }
            } catch (ShoppingListApiException e) {
                Integer status = e.getHttpStatus();
                if (operation != null && status != null && (status == 404 || status == 409 || status == 422)) {
                    save(operation, () -> {
                        database.rejectOperation(operation.id, status);
                        return true;
                    });
                } else {
                    handler.post(() -> finish(operation, false));
                }
            }
        });
    }

    private void save(SyncOperation operation, BooleanSupplier write) {
        handler.post(() -> {
            if (closed) {
                return;
            }
            storage.execute(() -> {
                boolean saved = false;
                try {
                    saved = write.getAsBoolean();
                    refresh.run();
                } catch (SQLiteException e) {
                    reportStorageError.accept(e);
                }
                boolean success = saved;
                handler.post(() -> finish(operation, success));
            });
        });
    }

    private void finish(SyncOperation operation, boolean success) {
        busy = false;
        if (closed) {
            return;
        }
        if (operation == null) {
            getSchedule.completed(success, pollMs);
        } else {
            postSchedule.completed(success, 0);
        }
        reportFailure.accept(getSchedule.failed || postSchedule.failed);
        wake();
    }

    private static final class RequestSchedule {
        long next;
        long backoff = MIN_BACKOFF_MS;
        boolean failed;

        void completed(boolean success, long poll) {
            failed = !success;
            next = SystemClock.elapsedRealtime() + (success ? poll : Math.max(poll, backoff));
            backoff = success ? MIN_BACKOFF_MS : Math.min(backoff * 2, MAX_BACKOFF_MS);
        }

        void reconnect() {
            next = 0;
            backoff = MIN_BACKOFF_MS;
        }
    }
}
