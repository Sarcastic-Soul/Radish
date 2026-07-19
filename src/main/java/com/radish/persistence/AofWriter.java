package com.radish.persistence;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Writes Redis commands to an Append-Only File (AOF) for persistence.
 *
 * <p>Uses a Producer-Consumer architecture:
 * <ul>
 *   <li>The NIO event loop (Producer) enqueues commands in-memory `O(1)`.</li>
 *   <li>A background thread (Consumer) drains the queue and writes to disk in batches.</li>
 *   <li>Implements an "everysec" fsync policy (flushes buffer to disk hardware every 1s).</li>
 * </ul>
 */
public class AofWriter implements Closeable {

    private final String filePath;
    private FileOutputStream fos;
    private BufferedOutputStream bos;
    private final BlockingQueue<AofCommand> queue;
    private final Thread writerThread;
    private final AtomicBoolean running = new AtomicBoolean(true);

    public AofWriter(String filePath) throws IOException {
        this.filePath = filePath;
        this.fos = new FileOutputStream(filePath, true); // append mode
        this.bos = new BufferedOutputStream(fos, 8192); // 8KB buffer
        this.queue = new ArrayBlockingQueue<>(100000); // Handle bursts up to 100k commands

        this.writerThread = new Thread(this::runWriterLoop, "Radish-AOF-Writer");
        this.writerThread.start();
    }

    /**
     * Enqueues a command to be written to disk asynchronously.
     */
    public void write(String command, List<String> args) {
        if (!running.get()) return;
        // Non-blocking in-memory enqueue. Drops if queue is full to avoid OOM or stalling the Event Loop.
        queue.offer(new AofCommand(command, args));
    }

    /**
     * Queues an internal command to swap the active AOF file with a compacted one.
     */
    public void triggerFileSwap(String tmpFilePath) {
        queue.offer(new AofCommand("INTERNAL_SWAP_FILE", List.of(tmpFilePath)));
    }

    private void runWriterLoop() {
        long lastSyncTime = System.currentTimeMillis();
        List<AofCommand> batch = new ArrayList<>(1000);

        while (running.get() || !queue.isEmpty()) {
            try {
                // Block up to 100ms for a command
                AofCommand cmd = queue.poll(100, TimeUnit.MILLISECONDS);
                if (cmd != null) {
                    if ("INTERNAL_SWAP_FILE".equals(cmd.command)) {
                        performFileSwap(cmd.args.get(0));
                        continue;
                    }
                    batch.add(cmd);
                    // Drain up to 999 more commands instantly if they are available
                    queue.drainTo(batch, 999);
                }

                // Write batch to in-memory OS buffer
                for (AofCommand c : batch) {
                    writeToBuffer(c);
                }
                batch.clear();

                // appendfsync everysec: Hard sync to disk every 1000ms
                long now = System.currentTimeMillis();
                if (now - lastSyncTime >= 1000) {
                    bos.flush();
                    fos.getFD().sync();
                    lastSyncTime = now;
                }

            } catch (Exception e) {
                if (running.get()) {
                    System.err.println("[AOF] Background writer error: " + e.getMessage());
                }
            }
        }
    }

    private void performFileSwap(String tmpFilePath) {
        try {
            bos.flush();
            fos.close();

            File tmpFile = new File(tmpFilePath);
            File activeFile = new File(this.filePath);

            if (activeFile.exists()) {
                activeFile.delete();
            }
            tmpFile.renameTo(activeFile);

            // Re-open file handles
            this.fos = new FileOutputStream(this.filePath, true);
            this.bos = new BufferedOutputStream(this.fos, 8192);
            System.out.println("[AOF] Successfully swapped compacted AOF file.");
        } catch (IOException e) {
            System.err.println("[AOF] Failed to swap compacted file: " + e.getMessage());
        }
    }

    private void writeToBuffer(AofCommand cmd) throws IOException {
        List<String> parts = new ArrayList<>();
        parts.add(cmd.command);
        parts.addAll(cmd.args);

        String header = "*" + parts.size() + "\r\n";
        bos.write(header.getBytes(StandardCharsets.UTF_8));
        
        for (String part : parts) {
            byte[] bytes = part.getBytes(StandardCharsets.UTF_8);
            String bulkHeader = "$" + bytes.length + "\r\n";
            bos.write(bulkHeader.getBytes(StandardCharsets.UTF_8));
            bos.write(bytes);
            bos.write("\r\n".getBytes(StandardCharsets.UTF_8));
        }
    }

    @Override
    public void close() throws IOException {
        running.set(false);
        try {
            writerThread.join(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        bos.flush();
        fos.getFD().sync();
        bos.close();
    }

    private static class AofCommand {
        final String command;
        final List<String> args;

        AofCommand(String command, List<String> args) {
            this.command = command;
            this.args = args;
        }
    }
}
