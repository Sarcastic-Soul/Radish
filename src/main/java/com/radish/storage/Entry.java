package com.radish.storage;

import com.radish.utils.TimeCache;

/**
 * A single entry in the key-value store.
 *
 * <p>Holds the value and an optional expiry timestamp.
 * A value of {@code -1} for {@code expiryTimeMillis} means no expiration.
 */
public class Entry {

    private Object value;
    private long expiryTimeMillis;
    private long lastAccessTime;

    public Entry(Object value) {
        this.value = value;
        this.expiryTimeMillis = -1; // No expiry by default
        this.lastAccessTime = TimeCache.currentMillis();
    }

    public Object getValue() {
        this.lastAccessTime = TimeCache.currentMillis(); // Update on access efficiently
        return value;
    }

    public void setValue(Object value) {
        this.value = value;
        this.lastAccessTime = TimeCache.currentMillis();
    }

    public long getLastAccessTime() {
        return lastAccessTime;
    }

    public long getExpiryTimeMillis() {
        return expiryTimeMillis;
    }

    public void setExpiryTimeMillis(long expiryTimeMillis) {
        this.expiryTimeMillis = expiryTimeMillis;
    }

    /**
     * Returns {@code true} if this entry has an expiry and that expiry has passed.
     */
    public boolean isExpired() {
        return expiryTimeMillis != -1 && TimeCache.currentMillis() > expiryTimeMillis;
    }

    /**
     * Returns {@code true} if this entry has an expiry set.
     */
    public boolean hasExpiry() {
        return expiryTimeMillis != -1;
    }
}
