package com.radish.transaction;

import com.radish.protocol.RespCommand;

import java.util.ArrayList;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Per-client transaction state for MULTI/EXEC/DISCARD/WATCH.
 *
 * <p>When a client issues MULTI, the session enters {@code inTransaction = true}.
 * Subsequent commands are queued (not executed) until EXEC or DISCARD is issued.
 */
public class TransactionState {

    private boolean inTransaction = false;
    private boolean dirtyWatch = false;
    private final List<RespCommand> queue = new ArrayList<>();
    private final Set<String> watchedKeys = new HashSet<>();

    public void begin() {
        inTransaction = true;
        queue.clear();
    }

    public void discard() {
        inTransaction = false;
        queue.clear();
    }

    public void enqueue(RespCommand command) {
        queue.add(command);
    }

    public List<RespCommand> flushQueue() {
        List<RespCommand> copy = new ArrayList<>(queue);
        inTransaction = false;
        queue.clear();
        return copy;
    }

    public boolean isInTransaction() {
        return inTransaction;
    }

    public int queueSize() {
        return queue.size();
    }

    public void markDirty() {
        this.dirtyWatch = true;
    }

    public boolean isDirty() {
        return dirtyWatch;
    }

    public void addWatchedKey(String key) {
        watchedKeys.add(key);
    }

    public Set<String> getWatchedKeys() {
        return new HashSet<>(watchedKeys);
    }

    public void clearWatch() {
        watchedKeys.clear();
        dirtyWatch = false;
    }
}
