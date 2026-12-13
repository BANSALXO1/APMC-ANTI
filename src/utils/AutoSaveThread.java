package utils;

import storage.DataStore;

/**
 * Background daemon thread that periodically persists dirty DataStore changes to disk.
 * Demonstrates Java Multithreading:
 *   - Implements Runnable and runs as a daemon Thread
 *   - Uses volatile lifecycle flag for clean cross-thread visibility
 *   - Relies on DataStore synchronization for thread-safe saves
 */
public class AutoSaveThread implements Runnable {
    private final DataStore dataStore;
    private final long intervalMillis;
    private volatile boolean running;
    private Thread workerThread;
    private int saveCount;

    public AutoSaveThread(DataStore dataStore, long intervalMillis) {
        this.dataStore = dataStore;
        this.intervalMillis = intervalMillis;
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
        return saveCount;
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
                dataStore.saveAll();
                saveCount++;
            }
        }
    }
}
