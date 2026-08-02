package com.radish.persistence;

import com.radish.storage.Entry;
import com.radish.storage.InMemoryStorage;
import com.radish.storage.SortedSetEntry;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Binary RDB snapshot writer for Radish.
 *
 * <p>Format:
 * <ul>
 *   <li>Magic & Version: "RADISH0001"</li>
 *   <li>Key-Value pairs with optional 8-byte millisecond expiry tags</li>
 *   <li>EOF marker 0xFF</li>
 * </ul>
 */
public class RdbWriter {

    public static final byte[] MAGIC = "RADISH".getBytes(StandardCharsets.UTF_8);
    public static final byte[] VERSION = "0001".getBytes(StandardCharsets.UTF_8);

    public static final byte TYPE_STRING = 0;
    public static final byte TYPE_LIST   = 1;
    public static final byte TYPE_HASH   = 2;
    public static final byte TYPE_SET    = 3;
    public static final byte TYPE_ZSET   = 4;

    public static final byte MARKER_EXPIRE = (byte) 0xFD;
    public static final byte MARKER_EOF    = (byte) 0xFF;

    public static synchronized boolean save(String filePath, InMemoryStorage storage) {
        String tmpPath = filePath + ".tmp";
        File tmpFile = new File(tmpPath);
        File targetFile = new File(filePath);

        try (FileOutputStream fos = new FileOutputStream(tmpFile);
             BufferedOutputStream bos = new BufferedOutputStream(fos, 65536);
             DataOutputStream dos = new DataOutputStream(bos)) {

            // Header
            dos.write(MAGIC);
            dos.write(VERSION);

            ConcurrentHashMap<String, Entry> store = storage.getRawStore();

            for (Map.Entry<String, Entry> entry : store.entrySet()) {
                String key = entry.getKey();
                Entry valEntry = entry.getValue();

                if (valEntry == null || valEntry.isExpired()) {
                    continue;
                }

                // Optional Expiry
                if (valEntry.hasExpiry()) {
                    dos.writeByte(MARKER_EXPIRE);
                    dos.writeLong(valEntry.getExpiryTimeMillis());
                }

                Object rawValue = valEntry.getValue();

                if (rawValue instanceof String strVal) {
                    dos.writeByte(TYPE_STRING);
                    writeString(dos, key);
                    writeString(dos, strVal);
                } else if (rawValue instanceof LinkedList<?> listVal) {
                    dos.writeByte(TYPE_LIST);
                    writeString(dos, key);
                    dos.writeInt(listVal.size());
                    for (Object item : listVal) {
                        writeString(dos, item.toString());
                    }
                } else if (rawValue instanceof ConcurrentHashMap<?, ?> hashVal) {
                    dos.writeByte(TYPE_HASH);
                    writeString(dos, key);
                    dos.writeInt(hashVal.size());
                    for (Map.Entry<?, ?> hEntry : hashVal.entrySet()) {
                        writeString(dos, hEntry.getKey().toString());
                        writeString(dos, hEntry.getValue().toString());
                    }
                } else if (rawValue instanceof HashSet<?> setVal) {
                    dos.writeByte(TYPE_SET);
                    writeString(dos, key);
                    dos.writeInt(setVal.size());
                    for (Object item : setVal) {
                        writeString(dos, item.toString());
                    }
                } else if (rawValue instanceof InMemoryStorage.ZSetData zsetVal) {
                    dos.writeByte(TYPE_ZSET);
                    writeString(dos, key);
                    Set<SortedSetEntry> zentries = zsetVal.getOrderedEntries();
                    dos.writeInt(zentries.size());
                    for (SortedSetEntry zentry : zentries) {
                        writeString(dos, zentry.getMember());
                        dos.writeDouble(zentry.getScore());
                    }
                }
            }

            dos.writeByte(MARKER_EOF);
            dos.flush();
            bos.flush();

            // Swap temp file to target path atomically
            if (targetFile.exists()) {
                targetFile.delete();
            }
            tmpFile.renameTo(targetFile);

            System.out.println("[RDB] Snapshot successfully saved to: " + filePath);
            return true;
        } catch (Exception e) {
            System.err.println("[RDB] Failed to save snapshot: " + e.getMessage());
            return false;
        }
    }

    public static void bgSave(String filePath, InMemoryStorage storage) {
        new Thread(() -> {
            System.out.println("[RDB] Background saving started...");
            save(filePath, storage);
        }, "Radish-RDB-BGSAVE").start();
    }

    private static void writeString(DataOutputStream dos, String str) throws IOException {
        byte[] bytes = str.getBytes(StandardCharsets.UTF_8);
        dos.writeInt(bytes.length);
        dos.write(bytes);
    }
}
