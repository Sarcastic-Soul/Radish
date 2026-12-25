package com.radish.test;

import com.radish.command.CommandDispatcher;
import com.radish.config.ServerConfig;
import com.radish.persistence.AofLoader;
import com.radish.persistence.AofWriter;
import com.radish.protocol.RespEncoder;
import com.radish.pubsub.PubSubManager;
import com.radish.server.RadishServer;

import com.radish.protocol.RespCommand;
import com.radish.protocol.RespSimpleString;
import com.radish.storage.InMemoryStorage;
import com.radish.storage.ScanResult;
import com.radish.storage.StorageEngine;
import com.radish.transaction.TransactionState;
import com.radish.transaction.WatchManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;

import java.util.List;

public class CommandExtensionTest {

    public static void main(String[] args) throws Exception {
        System.out.println("=== Starting Radish Extended Commands Integration Tests ===");

        testScan();
        testWatchOptimisticLocking();
        testExtendedExpiry();
        testExtendedStrings();
        testSetConditionsInAof();
        testNilReplyOverSocket();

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

    private static void testSetConditionsInAof() throws Exception {
        System.out.println("Testing SET NX/XX in the AOF...");
        File aof = File.createTempFile("radish-set", ".aof");
        aof.deleteOnExit();
        try (AofWriter writer = new AofWriter(aof.getPath())) {
            CommandDispatcher dispatcher = new CommandDispatcher(new InMemoryStorage(), new PubSubManager(), writer);
            dispatcher.dispatch(new RespCommand("SET", List.of("lock", "a", "nx", "PX", "20")));
            Thread.sleep(50);
            dispatcher.dispatch(new RespCommand("SET", List.of("lock", "b", "NX", "EX", "100")));
            dispatcher.dispatch(new RespCommand("SET", List.of("lock", "c", "NX")));    // fails
            dispatcher.dispatch(new RespCommand("SET", List.of("other", "d", "XX")));  // fails
        }

        String log = Files.readString(aof.toPath());
        if (log.contains("\r\nc\r\n") || log.contains("other")) {
            throw new RuntimeException("A failed NX/XX was written to the AOF: " + log);
        }

        // Replay runs faster than the first key expires, the later value must still win
        StorageEngine restored = new InMemoryStorage();
        new AofLoader(aof.getPath(), new CommandDispatcher(restored)).load();
        if (!"b".equals(restored.get("lock")) || restored.pttl("lock") <= 0) {
            throw new RuntimeException("AOF replay restored the wrong value: " + restored.get("lock"));
        }

        System.out.println("  ✓ Only successful SETs are logged and they replay correctly.");
    }

    private static void testNilReplyOverSocket() throws Exception {
        System.out.println("Testing nil replies over a socket...");
        int port = 6391;
        ServerConfig config = new ServerConfig();
        config.setPort(port);
        config.setAdminApiEnabled(false);
        config.setAofEnabled(false);
        config.setRdbEnabled(false);
        RadishServer server = new RadishServer(config);
        new Thread(server::start, "Radish-Nil-Test").start();
        Thread.sleep(500);

        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(2000);
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            for (String command : List.of("GET nosuchkey\r\n", "SET nosuchkey v XX\r\n")) {
                socket.getOutputStream().write(RespEncoder.encode(List.of((Object[]) command.trim().split(" "))));
                String reply = reader.readLine();
                if (!"$-1".equals(reply)) {
                    throw new RuntimeException("Expected nil for " + command.trim() + ", got: " + reply);
                }
            }
        } finally {
            server.stop();
        }

        System.out.println("  ✓ Missing keys and failed SET conditions reply with nil.");
    }
}
