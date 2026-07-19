package com.radish.utils;

/**
 * A low-latency time cache that avoids making expensive OS system calls
 * (like System.currentTimeMillis()) on every database read/write.
 *
 * <p>A single daemon thread updates the cached time every 10 milliseconds.
 * This provides sufficient precision for LRU tracking without the JNI overhead,
 * similar to how Redis caches its internal `server.unixtime`.
 */
public class TimeCache {

    private static volatile long currentTimeMillis = System.currentTimeMillis();

    static {
        Thread ticker = new Thread(() -> {
            while (true) {
                currentTimeMillis = System.currentTimeMillis();
                try {
                    Thread.sleep(10);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }, "radish-time-cache");
        ticker.setDaemon(true);
        ticker.start();
    }

    public static long currentMillis() {
        return currentTimeMillis;
    }
}
