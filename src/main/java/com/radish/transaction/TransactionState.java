package com.radish.transaction;

import com.radish.protocol.RespCommand;

import java.util.ArrayList;
import java.util.List;

/**
 * Per-client transaction state for MULTI/EXEC/DISCARD.
 *
 * <p>When a client issues MULTI, the session enters {@code inTransaction = true}.
 * Subsequent commands are queued (not executed) until EXEC or DISCARD is issued.
 */
public class TransactionState {

    private boolean inTransaction = false;
    private final List<RespCommand> queue = new ArrayList<>();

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
}
