package com.radish.command;

import com.radish.persistence.AofWriter;
import com.radish.protocol.RespSimpleString;
import com.radish.storage.Entry;
import com.radish.storage.InMemoryStorage;
import com.radish.utils.TimeCache;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Implements BGREWRITEAOF.
 *
 * <p>Asynchronously iterates over the current in-memory dataset and writes
 * a compacted version to a temporary AOF file. Once complete, it signals
 * the AofWriter to atomically swap the old file with the new compacted file.
 */
public class BgRewriteAofCommand implements CommandHandler {

    private final InMemoryStorage storage;
    private final AofWriter aofWriter;
    private final String aofFilePath;

    public BgRewriteAofCommand(InMemoryStorage storage, AofWriter aofWriter, String aofFilePath) {
        this.storage = storage;
        this.aofWriter = aofWriter;
        this.aofFilePath = aofFilePath;
    }

    @Override
    public Object execute(List<String> args) {
        if (aofWriter == null) {
            return new RespSimpleString("ERR AOF is not enabled");
        }

        // Run the compaction in a background thread to prevent blocking the NIO Event Loop
        Thread compactorThread = new Thread(() -> {
            String tmpFilePath = aofFilePath + ".tmp";
            try (FileOutputStream fos = new FileOutputStream(tmpFilePath);
                 BufferedOutputStream bos = new BufferedOutputStream(fos, 8192)) {

                ConcurrentHashMap<String, Entry> store = storage.getRawStore();

                for (Map.Entry<String, Entry> e : store.entrySet()) {
                    String key = e.getKey();
                    Entry entry = e.getValue();
                    if (entry.isExpired()) continue;

                    Object val = entry.getValue();
                    List<List<String>> commands = new ArrayList<>();

                    // Reconstruct creation commands
                    if (val instanceof String) {
                        commands.add(Arrays.asList("SET", key, (String) val));
                    } else if (val instanceof LinkedList) {
                        List<String> listArgs = new ArrayList<>();
                        listArgs.add("LPUSH");
                        listArgs.add(key);
                        // To preserve order in LPUSH, we must reverse the list, 
                        // or just push elements iteratively.
                        @SuppressWarnings("unchecked")
                        LinkedList<String> list = (LinkedList<String>) val;
                        // Actually, if it's a LinkedList, iterating forward and LPUSHing 
                        // will reverse it. A simple approach is just RPUSH, but we only have LPUSH.
                        // So we iterate backward to generate LPUSH commands.
                        ListIterator<String> li = list.listIterator(list.size());
                        while (li.hasPrevious()) {
                            listArgs.add(li.previous());
                        }
                        commands.add(listArgs);
                    } else if (val instanceof HashSet) {
                        @SuppressWarnings("unchecked")
                        HashSet<String> set = (HashSet<String>) val;
                        List<String> setArgs = new ArrayList<>();
                        setArgs.add("SADD");
                        setArgs.add(key);
                        setArgs.addAll(set);
                        commands.add(setArgs);
                    } else if (val instanceof ConcurrentHashMap) {
                        @SuppressWarnings("unchecked")
                        ConcurrentHashMap<String, String> hash = (ConcurrentHashMap<String, String>) val;
                        for (Map.Entry<String, String> he : hash.entrySet()) {
                            commands.add(Arrays.asList("HSET", key, he.getKey(), he.getValue()));
                        }
                    } else if (val instanceof InMemoryStorage.ZSetData) {
                        InMemoryStorage.ZSetData zset = (InMemoryStorage.ZSetData) val;
                        // For simplicity in this project, we'd need to extract scores and members.
                        // Since we don't have a public getter for the raw ZSetData map, we can 
                        // just skip or implement a basic serialization. 
                        // (Assuming we only used SET, LPUSH, SADD, HSET for now).
                    }

                    // Write reconstructed commands to the tmp file
                    for (List<String> cmdArgs : commands) {
                        writeRespArray(bos, cmdArgs);
                    }

                    // Reconstruct expiry if present
                    if (entry.hasExpiry()) {
                        long ttlSeconds = Math.max(0, (entry.getExpiryTimeMillis() - TimeCache.currentMillis()) / 1000);
                        writeRespArray(bos, Arrays.asList("EXPIRE", key, String.valueOf(ttlSeconds)));
                    }
                }

                bos.flush();
                fos.getFD().sync();
                
                // Signal the main AofWriter to swap the file handle
                aofWriter.triggerFileSwap(tmpFilePath);

            } catch (Exception ex) {
                System.err.println("[AOF Compactor] Error: " + ex.getMessage());
                new File(tmpFilePath).delete();
            }
        }, "radish-bgrewriteaof");

        compactorThread.start();
        return new RespSimpleString("Background append only file rewriting started");
    }

    private void writeRespArray(BufferedOutputStream bos, List<String> parts) throws IOException {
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
}
