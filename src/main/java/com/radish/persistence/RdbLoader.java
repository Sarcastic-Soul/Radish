package com.radish.persistence;

import com.radish.storage.StorageEngine;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Loads binary RDB snapshot files into Radish storage.
 */
public class RdbLoader {

    private final String filePath;
    private final StorageEngine storage;

    public RdbLoader(String filePath, StorageEngine storage) {
        this.filePath = filePath;
        this.storage = storage;
    }

    public int load() {
        File file = new File(filePath);
        if (!file.exists()) {
            System.out.println("[RDB] No existing RDB snapshot found at: " + filePath);
            return 0;
        }

        System.out.println("[RDB] Loading snapshot from: " + filePath);
        int loadedCount = 0;

        try (FileInputStream fis = new FileInputStream(file);
             BufferedInputStream bis = new BufferedInputStream(fis, 65536);
             DataInputStream dis = new DataInputStream(bis)) {

            byte[] magic = new byte[6];
            dis.readFully(magic);
            byte[] version = new byte[4];
            dis.readFully(version);

            if (!Arrays.equals(magic, RdbWriter.MAGIC) || !Arrays.equals(version, RdbWriter.VERSION)) {
                System.err.println("[RDB] Invalid format or version header in RDB file!");
                return 0;
            }

            while (dis.available() > 0) {
                byte tag = dis.readByte();
                if (tag == RdbWriter.MARKER_EOF) {
                    break;
                }

                long expiryMs = -1;
                if (tag == RdbWriter.MARKER_EXPIRE) {
                    expiryMs = dis.readLong();
                    tag = dis.readByte(); // read actual data type tag
                }

                String key = readString(dis);

                switch (tag) {
                    case RdbWriter.TYPE_STRING -> {
                        String val = readString(dis);
                        storage.set(key, val);
                    }
                    case RdbWriter.TYPE_LIST -> {
                        int size = dis.readInt();
                        List<String> items = new ArrayList<>(size);
                        for (int i = 0; i < size; i++) {
                            items.add(readString(dis));
                        }
                        // LPUSH prepends, so reverse to maintain order
                        Collections.reverse(items);
                        if (!items.isEmpty()) {
                            storage.lpush(key, items);
                        }
                    }
                    case RdbWriter.TYPE_HASH -> {
                        int size = dis.readInt();
                        for (int i = 0; i < size; i++) {
                            String field = readString(dis);
                            String val = readString(dis);
                            storage.hset(key, field, val);
                        }
                    }
                    case RdbWriter.TYPE_SET -> {
                        int size = dis.readInt();
                        List<String> members = new ArrayList<>(size);
                        for (int i = 0; i < size; i++) {
                            members.add(readString(dis));
                        }
                        if (!members.isEmpty()) {
                            storage.sadd(key, members);
                        }
                    }
                    case RdbWriter.TYPE_ZSET -> {
                        int size = dis.readInt();
                        for (int i = 0; i < size; i++) {
                            String member = readString(dis);
                            double score = dis.readDouble();
                            storage.zadd(key, score, member);
                        }
                    }
                    default -> {
                        System.err.println("[RDB] Unknown data type marker tag: " + tag);
                        return loadedCount;
                    }
                }

                if (expiryMs != -1) {
                    if (expiryMs <= System.currentTimeMillis()) {
                        // Expired, delete immediately
                        storage.delete(key);
                    } else {
                        storage.pexpireAt(key, expiryMs);
                    }
                }

                loadedCount++;
            }

        } catch (EOFException e) {
            // Reached EOF unexpectedly or cleanly
        } catch (Exception e) {
            System.err.println("[RDB] Error loading snapshot: " + e.getMessage());
        }

        System.out.println("[RDB] Snapshot load complete. " + loadedCount + " keys restored.");
        return loadedCount;
    }

    private String readString(DataInputStream dis) throws IOException {
        int len = dis.readInt();
        byte[] bytes = new byte[len];
        dis.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
