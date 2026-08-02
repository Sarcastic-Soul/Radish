package com.radish.test;

import com.radish.persistence.RdbLoader;
import com.radish.persistence.RdbWriter;
import com.radish.storage.InMemoryStorage;

import java.io.File;
import java.util.List;
import java.util.Set;

public class RdbPersistenceTest {

    public static void main(String[] args) throws Exception {
        System.out.println("=== Starting Radish RDB Snapshotting Tests ===");

        String rdbPath = "test_dump.rdb";
        String bgRdbPath = "test_bg_dump.rdb";

        // Clean previous test artifacts
        new File(rdbPath).delete();
        new File(bgRdbPath).delete();

        InMemoryStorage original = new InMemoryStorage();

        // 1. Populate original dataset
        original.set("strKey", "hello world");
        original.lpush("listKey", List.of("item1", "item2", "item3")); // prepends item3, item2, item1
        original.hset("hashKey", "field1", "val1");
        original.hset("hashKey", "field2", "val2");
        original.sadd("setKey", List.of("elem1", "elem2"));
        original.zadd("zsetKey", 10.5, "m1");
        original.zadd("zsetKey", 20.0, "m2");
        original.set("expireKey", "temp");
        original.pexpire("expireKey", 100000);

        // 2. Synchronous SAVE
        boolean saved = RdbWriter.save(rdbPath, original);
        if (!saved || !new File(rdbPath).exists()) {
            throw new RuntimeException("RdbWriter.save failed to create " + rdbPath);
        }
        System.out.println("  ✓ Synchronous SAVE completed.");

        // 3. Load into fresh storage
        InMemoryStorage restored = new InMemoryStorage();
        RdbLoader loader = new RdbLoader(rdbPath, restored);
        int loaded = loader.load();

        if (loaded < 6) {
            throw new RuntimeException("RdbLoader expected to restore at least 6 keys, got: " + loaded);
        }

        // 4. Verify restored state
        if (!"hello world".equals(restored.get("strKey"))) {
            throw new RuntimeException("Restored string value mismatch!");
        }

        List<String> listItems = restored.lrange("listKey", 0, -1);
        if (listItems.size() != 3 || !listItems.contains("item1")) {
            throw new RuntimeException("Restored list items mismatch: " + listItems);
        }

        if (!"val1".equals(restored.hget("hashKey", "field1"))) {
            throw new RuntimeException("Restored hash field value mismatch!");
        }

        Set<String> setMembers = restored.smembers("setKey");
        if (!setMembers.contains("elem1") || !setMembers.contains("elem2")) {
            throw new RuntimeException("Restored set members mismatch: " + setMembers);
        }

        List<String> zrange = restored.zrange("zsetKey", 0, -1);
        if (zrange.size() != 2 || !"m1".equals(zrange.get(0)) || !"m2".equals(zrange.get(1))) {
            throw new RuntimeException("Restored zset order/members mismatch: " + zrange);
        }

        if (restored.pttl("expireKey") <= 0) {
            throw new RuntimeException("Restored expiry key lost TTL!");
        }

        System.out.println("  ✓ Binary deserialization verified across Strings, Lists, Hashes, Sets, ZSets, and Expiries.");

        // 5. Asynchronous BGSAVE
        RdbWriter.bgSave(bgRdbPath, original);
        Thread.sleep(600);

        File bgFile = new File(bgRdbPath);
        if (!bgFile.exists() || bgFile.length() == 0) {
            throw new RuntimeException("Background BGSAVE file not found or empty!");
        }
        System.out.println("  ✓ Asynchronous BGSAVE background process verified.");

        // Cleanup
        new File(rdbPath).delete();
        new File(bgRdbPath).delete();

        System.out.println("✅ ALL RDB SNAPSHOTTING TESTS PASSED!");
    }
}
