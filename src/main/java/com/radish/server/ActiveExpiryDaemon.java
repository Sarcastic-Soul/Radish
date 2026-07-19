package com.radish.server;

import com.radish.storage.InMemoryStorage;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Background thread that periodically purges expired keys.
 *
 * <p>Implements the Redis probabilistic active expiry algorithm:
 * 1. Incrementally scans 20 keys from the database.
 * 2. Deletes any that are expired.
 * 3. If more than 25% (5 keys) were expired, repeats step 1 immediately.
 */
public class ActiveExpiryDaemon {

    private final InMemoryStorage storage;
    private final int intervalSeconds;
    private final ScheduledExecutorService scheduler;

    public ActiveExpiryDaemon(InMemoryStorage storage, int intervalSeconds) {
        this.storage = storage;
        this.intervalSeconds = intervalSeconds;
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "radish-expiry-daemon");
            t.setDaemon(true); // Don't block JVM shutdown
            return t;
        });
    }

    public void start() {
        // Run at least once per interval
        scheduler.scheduleAtFixedRate(() -> {
            try {
                int expiredCount;
                int iterations = 0;
                
                // The Probabilistic Expiry Loop
                do {
                    // Sample a batch of 20 keys
                    expiredCount = storage.scanAndPurge(20);
                    iterations++;
                    
                    // If > 25% (5 keys) were expired, there are likely many more expired keys.
                    // Loop again immediately. Cap at 500 iterations to prevent starving the CPU.
                } while (expiredCount >= 5 && iterations < 500);

            } catch (Exception e) {
                System.err.println("[Expiry Daemon] Error: " + e.getMessage());
            }
        }, intervalSeconds, intervalSeconds, TimeUnit.SECONDS);

        System.out.println("[Expiry Daemon] Started (Probabilistic Mode). Interval: " + intervalSeconds + "s");
    }

    public void stop() {
        scheduler.shutdownNow();
    }
}
