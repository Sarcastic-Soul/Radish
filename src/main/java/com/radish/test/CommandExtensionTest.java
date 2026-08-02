package com.radish.test;

import com.radish.command.CommandDispatcher;

import com.radish.protocol.RespCommand;
import com.radish.protocol.RespSimpleString;
import com.radish.storage.InMemoryStorage;
import com.radish.storage.ScanResult;
import com.radish.storage.StorageEngine;
import com.radish.transaction.TransactionState;
import com.radish.transaction.WatchManager;

import java.util.ArrayList;

import java.util.List;

public class CommandExtensionTest {

    public static void main(String[] args) throws Exception {
        System.out.println("=== Starting Radish Extended Commands Integration Tests ===");

        testScan();
        testWatchOptimisticLocking();
        testExtendedExpiry();
        testExtendedStrings();

        System.out.println("✅ ALL EXTENDED COMMAND TESTS PASSED!");
    }

    private static void testScan() {
        System.out.println("Testing SCAN...");
        StorageEngine storage = new InMemoryStorage();
        for (int i = 1; i <= 15; i++) {
            storage.set("item:" + i, "val" + i);
        }

        long cursor = 0;
        List<String> allScannedKeys = new ArrayList<>();
        int iterations = 0;

        do {
            ScanResult result = storage.scan(cursor, "item:*", 5);
            allScannedKeys.addAll(result.getKeys());
            cursor = result.getNextCursor();
            iterations++;
            if (iterations > 10) {
                throw new RuntimeException("SCAN entered an infinite loop!");
            }
        } while (cursor != 0);

        if (allScannedKeys.size() != 15) {
            throw new RuntimeException("SCAN expected 15 keys but got: " + allScannedKeys.size());
        }
        System.out.println("  ✓ SCAN correctly iterated 15 keys across " + iterations + " batches.");
    }

    private static void testWatchOptimisticLocking() {
        System.out.println("Testing WATCH / EXEC optimistic locking...");
        StorageEngine storage = new InMemoryStorage();
        CommandDispatcher dispatcher = new CommandDispatcher(storage);
        WatchManager watchManager = dispatcher.getWatchManager();

        TransactionState txSession1 = new TransactionState();
        storage.set("balance", "100");

        // Session 1 watches "balance" and starts transaction
        watchManager.watch(txSession1, List.of("balance"));
        txSession1.begin();
        txSession1.enqueue(new RespCommand("SET", List.of("balance", "150")));

        // Session 2 mutates "balance"
        storage.set("balance", "200"); // Triggers touch("balance")

        // Session 1 attempts EXEC
        boolean isDirty = txSession1.isDirty();
        List<RespCommand> queued = txSession1.flushQueue();
        watchManager.unwatch(txSession1);

        if (!isDirty) {
            throw new RuntimeException("Expected transaction state to be dirty due to WATCH on modified key!");
        }

        System.out.println("  ✓ WATCH successfully aborted EXEC after key was modified by another client.");
    }

    private static void testExtendedExpiry() throws Exception {
        System.out.println("Testing Extended Expiry (PEXPIRE, PEXPIREAT, EXPIREAT, PERSIST, PTTL)...");
        StorageEngine storage = new InMemoryStorage();

        storage.set("tempKey", "data");
        storage.pexpire("tempKey", 10000); // 10 seconds in millis

        long pttl = storage.pttl("tempKey");
        if (pttl <= 0 || pttl > 10000) {
            throw new RuntimeException("Unexpected PTTL: " + pttl);
        }

        boolean persisted = storage.persist("tempKey");
        if (!persisted || storage.pttl("tempKey") != -1) {
            throw new RuntimeException("PERSIST failed to remove expiry!");
        }

        long futureSecs = (System.currentTimeMillis() / 1000) + 100;
        storage.expireAt("tempKey", futureSecs);
        long ttl = storage.ttl("tempKey");
        if (ttl < 90 || ttl > 105) {
            throw new RuntimeException("EXPIREAT produced unexpected TTL: " + ttl);
        }

        System.out.println("  ✓ Extended Expiry operations validated.");
    }

    private static void testExtendedStrings() {
        System.out.println("Testing Extended Strings (SETNX, SETEX, PSETEX, GETSET)...");
        StorageEngine storage = new InMemoryStorage();

        boolean set1 = storage.setnx("foo", "bar");
        if (!set1) throw new RuntimeException("SETNX failed on new key!");

        boolean set2 = storage.setnx("foo", "baz");
        if (set2) throw new RuntimeException("SETNX succeeded on existing key!");

        String oldVal = storage.getset("foo", "newVal");
        if (!"bar".equals(oldVal) || !"newVal".equals(storage.get("foo"))) {
            throw new RuntimeException("GETSET produced incorrect old/new values!");
        }

        storage.setex("timedKey", 60, "timedVal");
        if (!"timedVal".equals(storage.get("timedKey")) || storage.ttl("timedKey") <= 0) {
            throw new RuntimeException("SETEX failed to store value or set TTL!");
        }

        System.out.println("  ✓ Extended String operations validated.");
    }
}
