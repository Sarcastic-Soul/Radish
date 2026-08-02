package com.radish.storage;

import java.util.List;

/**
 * Result DTO for the SCAN command.
 */
public class ScanResult {
    private final long nextCursor;
    private final List<String> keys;

    public ScanResult(long nextCursor, List<String> keys) {
        this.nextCursor = nextCursor;
        this.keys = keys;
    }

    public long getNextCursor() {
        return nextCursor;
    }

    public List<String> getKeys() {
        return keys;
    }
}
