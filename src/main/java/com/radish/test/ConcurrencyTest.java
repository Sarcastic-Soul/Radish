package com.radish.test;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * Concurrency stress test suite for the Radish server.
 *
 * <p>Connects directly via raw sockets (no client library) to test:
 * <ol>
 *   <li>Parallel SET/GET with many threads</li>
 *   <li>Atomic INCR under concurrent load</li>
 *   <li>Concurrent LPUSH/LPOP on the same list</li>
 *   <li>Mixed read/write workload</li>
 *   <li>Race condition detection on shared keys</li>
 * </ol>
 *
 * <p>Run against a live Radish server on localhost:6379.
 */
import com.radish.config.ServerConfig;
import com.radish.server.RadishServer;

public class ConcurrencyTest {

    private static final String HOST = "localhost";
    private static final int PORT = 6379;

    // ANSI colours
    private static final String GREEN  = "\u001B[32m";
    private static final String RED    = "\u001B[31m";
    private static final String YELLOW = "\u001B[33m";
    private static final String CYAN   = "\u001B[36m";
    private static final String RESET  = "\u001B[0m";

    private final AtomicInteger passed = new AtomicInteger(0);
    private final AtomicInteger failed = new AtomicInteger(0);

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
            new Thread(s::start, "ConcurrencyTest-AutoServer").start();
            Thread.sleep(1000);
        }

        try {
            new ConcurrencyTest().runAll();
        } finally {
            if (autoServer != null) {
                autoServer.stop();
            }
        }
    }

    private void runAll() throws Exception {
        System.out.println(CYAN + "╔══════════════════════════════════════════╗" + RESET);
        System.out.println(CYAN + "║   Radish Concurrency Test Suite          ║" + RESET);
        System.out.println(CYAN + "╚══════════════════════════════════════════╝" + RESET);
        System.out.println();

        // Flush before tests
        send(null, "FLUSHALL");

        test1_ParallelSetGet();
        test2_AtomicIncr();
        test3_ConcurrentListPush();
        test4_MixedWorkload();
        test5_KeyIsolation();

        System.out.println();
        System.out.println("─".repeat(44));
        System.out.printf("  Results: %s%d passed%s  %s%d failed%s%n",
            GREEN, passed.get(), RESET, RED, failed.get(), RESET);
        System.out.println("─".repeat(44));

        if (failed.get() > 0) System.exit(1);
    }

    // ── Test 1: Parallel SET/GET ───────────────────────────────────

    private void test1_ParallelSetGet() throws Exception {
        int threads = 20;
        int opsPerThread = 50;
        String testName = "Parallel SET/GET (20 threads × 50 ops)";
        AtomicInteger errors = new AtomicInteger(0);

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch latch = new CountDownLatch(threads);

        for (int t = 0; t < threads; t++) {
            final int threadId = t;
            pool.submit(() -> {
                try {
                    for (int i = 0; i < opsPerThread; i++) {
                        String key = "t" + threadId + "_k" + i;
                        String val = "val_" + threadId + "_" + i;
                        send(null, "SET " + key + " " + val);
                        String got = send(null, "GET " + key);
                        if (!("\"" + val + "\"").equals(got.trim()) && !val.equals(got.trim())) {
                            errors.incrementAndGet();
                        }
                    }
                } catch (Exception e) {
                    errors.incrementAndGet();
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(30, TimeUnit.SECONDS);
        pool.shutdown();

        boolean ok = errors.get() == 0;
        printResult(testName, ok, ok ? "All " + (threads * opsPerThread) + " SET/GET pairs correct"
                                     : errors.get() + " errors detected");
    }

    // ── Test 2: Atomic INCR under concurrent load ──────────────────

    private void test2_AtomicIncr() throws Exception {
        int threads = 50;
        int incrsPerThread = 100;
        int expected = threads * incrsPerThread;
        String testName = "Atomic INCR (50 threads × 100 increments)";

        send(null, "SET incr_counter 0");

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch latch = new CountDownLatch(threads);

        for (int t = 0; t < threads; t++) {
            pool.submit(() -> {
                try {
                    for (int i = 0; i < incrsPerThread; i++) {
                        send(null, "INCR incr_counter");
                    }
                } catch (Exception e) {
                    // ignore connection blips
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(30, TimeUnit.SECONDS);
        pool.shutdown();

        String result = send(null, "GET incr_counter");
        int actual = Integer.parseInt(result.replaceAll("[^0-9]", ""));
        boolean ok = actual == expected;
        printResult(testName, ok,
            "Expected: " + expected + "  Got: " + actual + (ok ? "" : " ← DATA RACE DETECTED"));
    }

    // ── Test 3: Concurrent LPUSH / LPOP ───────────────────────────

    private void test3_ConcurrentListPush() throws Exception {
        int producers = 10;
        int pushPerProducer = 30;
        int totalExpected = producers * pushPerProducer;
        String testName = "Concurrent LPUSH (10 producers × 30 pushes)";
        AtomicInteger errors = new AtomicInteger(0);

        send(null, "DEL shared_list");
        ExecutorService pool = Executors.newFixedThreadPool(producers);
        CountDownLatch latch = new CountDownLatch(producers);

        for (int t = 0; t < producers; t++) {
            final int tid = t;
            pool.submit(() -> {
                try {
                    for (int i = 0; i < pushPerProducer; i++) {
                        String resp = send(null, "LPUSH shared_list item_" + tid + "_" + i);
                        if (resp.contains("error") || resp.contains("ERR")) errors.incrementAndGet();
                    }
                } catch (Exception e) {
                    errors.incrementAndGet();
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(30, TimeUnit.SECONDS);
        pool.shutdown();

        String lenResp = send(null, "LRANGE shared_list 0 -1");
        // Count items by newlines in multi-bulk response
        int itemCount = countListItems(lenResp);
        boolean ok = itemCount == totalExpected && errors.get() == 0;
        printResult(testName, ok,
            "Expected " + totalExpected + " items in list. Got: " + itemCount);
    }

    // ── Test 4: Mixed read/write workload ──────────────────────────

    private void test4_MixedWorkload() throws Exception {
        int readers = 15;
        int writers = 5;
        int opsEach = 40;
        String testName = "Mixed Workload (15 readers + 5 writers)";
        AtomicInteger writeErrors = new AtomicInteger(0);
        AtomicInteger readErrors  = new AtomicInteger(0);

        send(null, "SET mix_key baseline");

        ExecutorService pool = Executors.newFixedThreadPool(readers + writers);
        CountDownLatch latch = new CountDownLatch(readers + writers);

        // Writers
        for (int w = 0; w < writers; w++) {
            final int wid = w;
            pool.submit(() -> {
                try {
                    for (int i = 0; i < opsEach; i++) {
                        String r = send(null, "SET mix_key writer_" + wid + "_" + i);
                        if (!r.contains("OK")) writeErrors.incrementAndGet();
                    }
                } catch (Exception e) {
                    writeErrors.incrementAndGet();
                } finally {
                    latch.countDown();
                }
            });
        }

        // Readers
        for (int r = 0; r < readers; r++) {
            pool.submit(() -> {
                try {
                    for (int i = 0; i < opsEach; i++) {
                        String val = send(null, "GET mix_key");
                        if (val == null || val.isBlank()) readErrors.incrementAndGet();
                    }
                } catch (Exception e) {
                    readErrors.incrementAndGet();
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(30, TimeUnit.SECONDS);
        pool.shutdown();

        boolean ok = writeErrors.get() == 0 && readErrors.get() == 0;
        printResult(testName, ok,
            "Write errors: " + writeErrors.get() + "  Read errors: " + readErrors.get());
    }

    // ── Test 5: Key isolation — threads don't bleed into each other ─

    private void test5_KeyIsolation() throws Exception {
        int threads = 30;
        int opsEach = 20;
        String testName = "Key Isolation (30 threads with private namespaces)";
        AtomicInteger errors = new AtomicInteger(0);

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch latch = new CountDownLatch(threads);

        for (int t = 0; t < threads; t++) {
            final int tid = t;
            pool.submit(() -> {
                try {
                    String myKey = "isolated_" + tid;
                    // Set a unique value then read it back many times
                    send(null, "SET " + myKey + " " + tid);
                    for (int i = 0; i < opsEach; i++) {
                        String val = send(null, "GET " + myKey);
                        int actual = Integer.parseInt(val.replaceAll("[^0-9]", ""));
                        if (actual != tid) errors.incrementAndGet();
                    }
                } catch (Exception e) {
                    errors.incrementAndGet();
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(30, TimeUnit.SECONDS);
        pool.shutdown();

        boolean ok = errors.get() == 0;
        printResult(testName, ok,
            ok ? "No cross-thread key pollution detected"
               : errors.get() + " isolation violations");
    }

    // ── Helpers ────────────────────────────────────────────────────

    /**
     * Opens a fresh connection, sends an inline command, reads one response line, closes.
     */
    private String send(Object ignored, String command) throws Exception {
        try (Socket s = new Socket(HOST, PORT)) {
            s.setSoTimeout(5000);
            OutputStream out = s.getOutputStream();
            BufferedReader in = new BufferedReader(
                new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));

            // Send as inline command
            out.write((command + "\r\n").getBytes(StandardCharsets.UTF_8));
            out.flush();

            // Read response (first line tells us type and content)
            String line = in.readLine();
            if (line == null) return "";

            char type = line.charAt(0);
            if (type == '+' || type == ':' || type == '-') {
                return line.substring(1); // simple string, integer, error
            } else if (type == '$') {
                int len = Integer.parseInt(line.substring(1));
                if (len == -1) return "(nil)";
                char[] buf = new char[len];
                in.read(buf);
                return new String(buf);
            } else if (type == '*') {
                int count = Integer.parseInt(line.substring(1));
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < count; i++) {
                    String hdr = in.readLine(); // $N
                    if (hdr == null) break;
                    int elemLen = Integer.parseInt(hdr.substring(1));
                    char[] buf = new char[elemLen];
                    in.read(buf);
                    in.readLine(); // consume \r\n
                    if (i > 0) sb.append("\n");
                    sb.append(i + 1).append(") ").append(new String(buf));
                }
                return sb.toString();
            }
            return line;
        }
    }

    private int countListItems(String lrangeResponse) {
        if (lrangeResponse == null || lrangeResponse.isBlank()) return 0;
        return (int) lrangeResponse.lines().count();
    }

    private void printResult(String name, boolean ok, String detail) {
        String icon   = ok ? GREEN + "  ✓" : RED + "  ✗";
        String status = ok ? GREEN + "PASS" : RED + "FAIL";
        System.out.printf("%s  %-46s  %s%s%n", icon, name, status, RESET);
        System.out.printf("       %s%s%s%n", YELLOW, detail, RESET);
        System.out.println();
        if (ok) passed.incrementAndGet();
        else    failed.incrementAndGet();
    }
}
