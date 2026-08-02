package com.radish.transaction;

import java.util.Collection;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages WATCH keys across client sessions for optimistic locking.
 */
public class WatchManager {

    private final ConcurrentHashMap<String, Set<TransactionState>> watchedKeys = new ConcurrentHashMap<>();

    public void watch(TransactionState tx, Collection<String> keys) {
        if (tx == null || keys == null) return;
        for (String key : keys) {
            tx.addWatchedKey(key);
            watchedKeys.computeIfAbsent(key, k -> ConcurrentHashMap.newKeySet()).add(tx);
        }
    }

    public void unwatch(TransactionState tx) {
        if (tx == null) return;
        Set<String> keys = tx.getWatchedKeys();
        for (String key : keys) {
            Set<TransactionState> txs = watchedKeys.get(key);
            if (txs != null) {
                txs.remove(tx);
                if (txs.isEmpty()) {
                    watchedKeys.remove(key);
                }
            }
        }
        tx.clearWatch();
    }

    public void touch(String key) {
        if (key == null) return;
        Set<TransactionState> txs = watchedKeys.get(key);
        if (txs != null && !txs.isEmpty()) {
            for (TransactionState tx : txs) {
                tx.markDirty();
            }
        }
    }
}
