package com.radish.server;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks active client connections so the server can close them all
 * on shutdown.
 */
public class ConnectionManager {

    private final Set<NioSession> activeConnections = Collections.newSetFromMap(new ConcurrentHashMap<>());

    public void add(NioSession handler) {
        activeConnections.add(handler);
    }

    public void remove(NioSession handler) {
        activeConnections.remove(handler);
    }

    /**
     * Closes every active connection. Called during server shutdown.
     */
    public void closeAll() {
        for (NioSession handler : activeConnections) {
            handler.close();
        }
        activeConnections.clear();
    }

    public int getActiveCount() {
        return activeConnections.size();
    }
}
