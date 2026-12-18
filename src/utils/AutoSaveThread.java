package utils;

import storage.DataStore;
import storage.DatabaseManager;

import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Background daemon thread that periodically persists dirty DataStore changes.
 * Syncs to MySQL via DatabaseManager when connected, or falls back to DataStore file saves.
 *
 * Demonstrates Java Multithreading:
 *   - Implements Runnable and runs as a daemon Thread
 *   - Uses volatile lifecycle flag and AtomicInteger for cross-thread visibility
 *   - Relies on DataStore synchronization for thread-safe saves
 */
public class AutoSaveThread implements Runnable {
    private final DataStore dataStore;
    private final DatabaseManager databaseManager;
    private final long intervalMillis;
    private volatile boolean running;
    private Thread workerThread;
    private final AtomicInteger saveCount = new AtomicInteger(0);

    public AutoSaveThread(DataStore dataStore, long intervalMillis) {
        this(dataStore, intervalMillis, null);
    }

    public AutoSaveThread(DataStore dataStore, long intervalMillis, DatabaseManager databaseManager) {
        this.dataStore = dataStore;
        this.intervalMillis = intervalMillis;
        this.databaseManager = databaseManager;
    }

    /**
     * Starts the background auto-save daemon thread.
     */
    public synchronized void start() {
        if (running) {
            return;
        }
        running = true;
        workerThread = new Thread(this, "APMC-AutoSave-Daemon");
        workerThread.setDaemon(true);
        workerThread.start();
    }

    /**
     * Signals the daemon thread to stop and waits briefly for clean exit.
     */
    public void stopGracefully() {
        running = false;
        Thread t = workerThread;
        if (t != null) {
            t.interrupt();
            try {
                t.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public boolean isRunning() {
        return running && workerThread != null && workerThread.isAlive();
    }

    public int getSaveCount() {
        return saveCount.get();
    }

    @Override
    public void run() {
        while (running) {
            try {
                Thread.sleep(intervalMillis);
            } catch (InterruptedException e) {
                if (!running) {
                    break;
                }
            }
            if (running && dataStore.isDirty()) {
                if (databaseManager != null && databaseManager.isConnected()) {
                    try {
                        databaseManager.syncToDatabase(dataStore);
                        dataStore.clearDirty();
                        saveCount.incrementAndGet();
                        continue;
                    } catch (SQLException ignored) {
                        // Fall back to file persistence if DB temporarily fails
                    }
                }
                dataStore.saveAll();
                saveCount.incrementAndGet();
            }
        }
    }
}
