package com.radish.test;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * High-volume stress test for the Radish server.
 *
 * <p>Pushes the server to find throughput limits and stability under extreme load:
 * <ol>
 *   <li>Sequential throughput baseline (single-threaded, many ops)</li>
 *   <li>Concurrent throughput (many threads, measure ops/sec)</li>
 *   <li>Connection churn (rapid open/close cycle)</li>
 *   <li>Large value stress (1KB / 10KB / 100KB values)</li>
 *   <li>Key cardinality stress (100 000 unique keys)</li>
 * </ol>
 */
import com.radish.config.ServerConfig;
import com.radish.server.RadishServer;
import java.io.IOException;
import java.net.Socket;

public class StressTest {

    private static final String HOST = "localhost";
    private static final int PORT   = 6379;

    private static final String CYAN  = "\u001B[36m";
    private static final String GREEN = "\u001B[32m";
    private static final String YELLOW= "\u001B[33m";
    private static final String RESET = "\u001B[0m";

    public static void main(String[] args) throws Exception {
        RadishServer autoServer = null;
        try (Socket socket = new Socket(HOST, PORT)) {
            // Server is active
        } catch (IOException e) {
            ServerConfig config = new ServerConfig();
            config.setPort(PORT);
            config.setAofEnabled(false);
            config.setRdbEnabled(false);
            config.setAdminApiEnabled(false);
            autoServer = new RadishServer(config);
            RadishServer s = autoServer;
            new Thread(s::start, "StressTest-AutoServer").start();
            Thread.sleep(1000);
        }

        try {
            new StressTest().runAll();
        } finally {
            if (autoServer != null) {
                autoServer.stop();
            }
        }
    }

    private void runAll() throws Exception {
        System.out.println(CYAN + "╔══════════════════════════════════════════╗" + RESET);
        System.out.println(CYAN + "║   Radish Stress Test Suite               ║" + RESET);
        System.out.println(CYAN + "╚══════════════════════════════════════════╝" + RESET);
        System.out.println();

        send("FLUSHALL");

        test1_SequentialThroughput();
        test2_ConcurrentThroughput();
        test3_ConnectionChurn();
        test4_LargeValues();
        test5_KeyCardinality();

        System.out.println(GREEN + "All stress tests completed." + RESET);
    }

    // ── Test 1: Sequential baseline ────────────────────────────────

    private void test1_SequentialThroughput() throws Exception {
        int ops = 10_000;
        header("Sequential Throughput — " + ops + " SET + GET (single thread)");

        long start = System.nanoTime();
        for (int i = 0; i < ops; i++) {
            send("SET seq_key_" + i + " value_" + i);
        }
        long setMs = (System.nanoTime() - start) / 1_000_000;

        start = System.nanoTime();
        for (int i = 0; i < ops; i++) {
            send("GET seq_key_" + i);
        }
        long getMs = (System.nanoTime() - start) / 1_000_000;

        long setOps = ops * 1000L / Math.max(setMs, 1);
        long getOps = ops * 1000L / Math.max(getMs, 1);

        stat("SET", ops + " ops in " + setMs + "ms → " + setOps + " ops/sec");
        stat("GET", ops + " ops in " + getMs + "ms → " + getOps + " ops/sec");
        System.out.println();
    }

    // ── Test 2: Concurrent throughput ──────────────────────────────

    private void test2_ConcurrentThroughput() throws Exception {
        int[] threadCounts = {1, 5, 10, 20, 50};
        int opsPerThread   = 500;
        header("Concurrent Throughput — " + opsPerThread + " SET ops per thread");

        for (int numThreads : threadCounts) {
            AtomicInteger done = new AtomicInteger(0);
            ExecutorService pool = Executors.newFixedThreadPool(numThreads);
            CountDownLatch latch = new CountDownLatch(numThreads);

            long start = System.nanoTime();
            for (int t = 0; t < numThreads; t++) {
                final int tid = t;
                pool.submit(() -> {
                    try {
                        for (int i = 0; i < opsPerThread; i++) {
                            send("SET conc_" + tid + "_" + i + " v");
                            done.incrementAndGet();
                        }
                    } catch (Exception e) {
                        // count misses
                    } finally {
                        latch.countDown();
                    }
                });
            }
            latch.await(30, TimeUnit.SECONDS);
            pool.shutdown();

            long elapsedMs = (System.nanoTime() - start) / 1_000_000;
            long totalOps  = done.get();
            long opsPerSec = totalOps * 1000L / Math.max(elapsedMs, 1);
            stat(numThreads + " threads", totalOps + " ops in " + elapsedMs + "ms → " + opsPerSec + " ops/sec");
        }
        System.out.println();
    }

    // ── Test 3: Connection churn ───────────────────────────────────

    private void test3_ConnectionChurn() throws Exception {
        int connections = 1_000;
        header("Connection Churn — " + connections + " rapid connect/PING/disconnect cycles");

        AtomicInteger success = new AtomicInteger(0);
        AtomicInteger errors  = new AtomicInteger(0);
        long start = System.nanoTime();

        ExecutorService pool = Executors.newFixedThreadPool(50);
        CountDownLatch latch = new CountDownLatch(connections);

        for (int i = 0; i < connections; i++) {
            pool.submit(() -> {
                try {
                    String resp = send("PING");
                    if ("PONG".equals(resp)) success.incrementAndGet();
                    else errors.incrementAndGet();
                } catch (Exception e) {
                    errors.incrementAndGet();
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(30, TimeUnit.SECONDS);
        pool.shutdown();

        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        stat("Connections", success.get() + " / " + connections + " successful in " + elapsedMs + "ms");
        if (errors.get() > 0) stat("Errors", errors.get() + " connections failed");
        System.out.println();
    }

    // ── Test 4: Large value stress ─────────────────────────────────

    private void test4_LargeValues() throws Exception {
        header("Large Value Stress — 1 KB / 10 KB / 100 KB");

        int[] sizes = {1024, 10 * 1024, 100 * 1024};
        String[] labels = {"1 KB", "10 KB", "100 KB"};

        for (int i = 0; i < sizes.length; i++) {
            String value = "X".repeat(sizes[i]);
            String key   = "large_" + labels[i].replace(" ", "");

            // Build a RESP-format SET since inline command won't work for large values
            long start = System.nanoTime();
            sendResp("SET", key, value);
            long setMs = (System.nanoTime() - start) / 1_000_000;

            start = System.nanoTime();
            String got = send("GET " + key);
            long getMs = (System.nanoTime() - start) / 1_000_000;

            boolean ok = got != null && got.length() == sizes[i];
            stat(labels[i], "SET " + setMs + "ms  GET " + getMs + "ms  Roundtrip integrity: " + (ok ? "✓" : "✗"));
        }
        System.out.println();
    }

    // ── Test 5: Key cardinality ────────────────────────────────────

    private void test5_KeyCardinality() throws Exception {
        int keyCount = 100_000;
        header("Key Cardinality — write " + keyCount + " unique keys");

        long start = System.nanoTime();
        for (int i = 0; i < keyCount; i++) {
            send("SET kcard_" + i + " " + i);
        }
        long writeMs = (System.nanoTime() - start) / 1_000_000;

        start = System.nanoTime();
        String dbSize = send("DBSIZE");
        long dbMs = (System.nanoTime() - start) / 1_000_000;

        long opsPerSec = keyCount * 1000L / Math.max(writeMs, 1);
        stat("Write", keyCount + " keys in " + writeMs + "ms → " + opsPerSec + " ops/sec");
        stat("DBSIZE", "Reported: " + dbSize.replaceAll("[^0-9]", "") + " keys  (query in " + dbMs + "ms)");
        System.out.println();

        // Cleanup
        send("FLUSHALL");
    }

    // ── Helpers ────────────────────────────────────────────────────

    private String send(String command) throws Exception {
        try (Socket s = new Socket(HOST, PORT)) {
            s.setSoTimeout(10_000);
            OutputStream out = s.getOutputStream();
            BufferedReader in = new BufferedReader(
                new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));

            out.write((command + "\r\n").getBytes(StandardCharsets.UTF_8));
            out.flush();

            String line = in.readLine();
            if (line == null) return "";
            char type = line.charAt(0);
            if (type == '+' || type == ':' || type == '-') return line.substring(1);
            if (type == '$') {
                int len = Integer.parseInt(line.substring(1));
                if (len == -1) return "(nil)";
                char[] buf = new char[len];
                int read = 0;
                while (read < len) read += in.read(buf, read, len - read);
                return new String(buf, 0, len);
            }
            return line;
        }
    }

    /** Sends a command as a proper RESP array — needed for binary-safe large values. */
    private String sendResp(String... parts) throws Exception {
        try (Socket s = new Socket(HOST, PORT)) {
            s.setSoTimeout(30_000);
            OutputStream out = s.getOutputStream();
            BufferedReader in = new BufferedReader(
                new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));

            StringBuilder sb = new StringBuilder();
            sb.append("*").append(parts.length).append("\r\n");
            for (String p : parts) {
                byte[] bytes = p.getBytes(StandardCharsets.UTF_8);
                sb.append("$").append(bytes.length).append("\r\n").append(p).append("\r\n");
            }
            out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            out.flush();

            String line = in.readLine();
            if (line == null) return "";
            char type = line.charAt(0);
            if (type == '+' || type == ':' || type == '-') return line.substring(1);
            if (type == '$') {
                int len = Integer.parseInt(line.substring(1));
                if (len == -1) return "(nil)";
                char[] buf = new char[len];
                int read = 0;
                while (read < len) read += in.read(buf, read, len - read);
                return new String(buf, 0, len);
            }
            return line;
        }
    }

    private void header(String title) {
        System.out.println(CYAN + "▶ " + title + RESET);
    }

    private void stat(String label, String value) {
        System.out.printf("  %-16s  %s%s%s%n", label, YELLOW, value, RESET);
    }
}
