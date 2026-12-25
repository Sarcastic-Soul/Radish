package com.radish.test;

import com.radish.command.*;
import com.radish.protocol.*;
import com.radish.storage.InMemoryStorage;
import com.radish.storage.ScanResult;

import java.io.File;
import java.util.List;
import java.util.Set;

public class CommandHandlerUnitTest {

    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        System.out.println("=== Starting Command Handlers Unit Tests ===");

        InMemoryStorage storage = new InMemoryStorage(1000);

        // 1. Strings (SET, GET, DEL, EXISTS)
        System.out.println("Testing Strings (SET, GET, DEL, EXISTS)...");
        SetCommand setCmd = new SetCommand(storage);
        GetCommand getCmd = new GetCommand(storage);
        DelCommand delCmd = new DelCommand(storage);
        ExistsCommand existsCmd = new ExistsCommand(storage);

        assertEquals(RespSimpleString.OK, setCmd.execute(List.of("k1", "v1")));
        assertEquals("v1", getCmd.execute(List.of("k1")));
        assertEquals(1L, existsCmd.execute(List.of("k1")));
        assertEquals(1L, delCmd.execute(List.of("k1")));
        assertEquals(null, getCmd.execute(List.of("k1")));

        // 2. Integers (INCR, DECR)
        System.out.println("Testing Numeric Ops (INCR, DECR)...");
        IncrCommand incrCmd = new IncrCommand(storage);
        DecrCommand decrCmd = new DecrCommand(storage);

        assertEquals(1L, incrCmd.execute(List.of("cnt")));
        assertEquals(2L, incrCmd.execute(List.of("cnt")));
        assertEquals(1L, decrCmd.execute(List.of("cnt")));

        // 3. Lists (LPUSH, LPOP, LRANGE)
        System.out.println("Testing Lists (LPUSH, LPOP, LRANGE)...");
        LpushCommand lpushCmd = new LpushCommand(storage);
        LpopCommand lpopCmd = new LpopCommand(storage);
        LrangeCommand lrangeCmd = new LrangeCommand(storage);

        assertEquals(2L, lpushCmd.execute(List.of("mylist", "a", "b")));
        assertEquals(List.of("b", "a"), lrangeCmd.execute(List.of("mylist", "0", "-1")));
        assertEquals("b", lpopCmd.execute(List.of("mylist")));

        // 4. Hashes (HSET, HGET)
        System.out.println("Testing Hashes (HSET, HGET)...");
        HsetCommand hsetCmd = new HsetCommand(storage);
        HgetCommand hgetCmd = new HgetCommand(storage);

        assertEquals(1L, hsetCmd.execute(List.of("myhash", "field1", "val1")));
        assertEquals("val1", hgetCmd.execute(List.of("myhash", "field1")));

        // 5. Sets (SADD, SREM, SMEMBERS)
        System.out.println("Testing Sets (SADD, SREM, SMEMBERS)...");
        SaddCommand saddCmd = new SaddCommand(storage);
        SremCommand sremCmd = new SremCommand(storage);
        SmembersCommand smembersCmd = new SmembersCommand(storage);

        assertEquals(2L, saddCmd.execute(List.of("myset", "m1", "m2")));
        assertEquals(Set.of("m1", "m2"), new java.util.HashSet<>((List<String>) smembersCmd.execute(List.of("myset"))));
        assertEquals(1L, sremCmd.execute(List.of("myset", "m1")));

        // 6. Extended Strings (SETNX, SETEX, GETSET)
        System.out.println("Testing Extended Strings (SETNX, SETEX, GETSET)...");
        SetnxCommand setnxCmd = new SetnxCommand(storage);
        SetexCommand setexCmd = new SetexCommand(storage);
        GetsetCommand getsetCmd = new GetsetCommand(storage);

        assertEquals(1L, setnxCmd.execute(List.of("nxKey", "first")));
        assertEquals(0L, setnxCmd.execute(List.of("nxKey", "second")));
        assertEquals("first", getCmd.execute(List.of("nxKey")));

        assertEquals("first", getsetCmd.execute(List.of("nxKey", "newFirst")));
        assertEquals("newFirst", getCmd.execute(List.of("nxKey")));

        assertEquals(RespSimpleString.OK, setexCmd.execute(List.of("exKey", "10", "exVal")));
        assertEquals("exVal", getCmd.execute(List.of("exKey")));

        // 7. Expiries & TTL (EXPIRE, TTL, PERSIST, PTTL)
        System.out.println("Testing Expiries (EXPIRE, TTL, PERSIST, PTTL)...");
        ExpireCommand expireCmd = new ExpireCommand(storage);
        TtlCommand ttlCmd = new TtlCommand(storage);
        PttlCommand pttlCmd = new PttlCommand(storage);
        PersistCommand persistCmd = new PersistCommand(storage);

        assertEquals(1L, expireCmd.execute(List.of("nxKey", "100")));
        long ttl = ((Number) ttlCmd.execute(List.of("nxKey"))).longValue();
        if (ttl <= 0 || ttl > 100) throw new RuntimeException("Unexpected TTL: " + ttl);

        long pttl = ((Number) pttlCmd.execute(List.of("nxKey"))).longValue();
        if (pttl <= 0 || pttl > 100000) throw new RuntimeException("Unexpected PTTL: " + pttl);

        assertEquals(1L, persistCmd.execute(List.of("nxKey")));
        assertEquals(-1L, ttlCmd.execute(List.of("nxKey")));

        // 8. SCAN & Utility Commands (SCAN, TYPE, DBSIZE, FLUSHALL)
        System.out.println("Testing SCAN & Utilities...");
        ScanCommand scanCmd = new ScanCommand(storage);
        TypeCommand typeCmd = new TypeCommand(storage);
        DbSizeCommand dbSizeCmd = new DbSizeCommand(storage);
        FlushAllCommand flushAllCmd = new FlushAllCommand(storage);

        assertEquals("string", typeCmd.execute(List.of("nxKey")));

        List<?> scanRes = (List<?>) scanCmd.execute(List.of("0", "COUNT", "10"));
        if (!"0".equals(scanRes.get(0))) throw new RuntimeException("SCAN cursor error");

        assertEquals(RespSimpleString.OK, flushAllCmd.execute(List.of()));
        assertEquals(0, dbSizeCmd.execute(List.of()));

        // 9. SET options (EX, PX, NX, XX)
        System.out.println("Testing SET options (EX, PX, NX, XX)...");
        assertEquals(RespSimpleString.OK, setCmd.execute(List.of("opt", "v1", "EX", "100")));
        long setTtl = ((Number) pttlCmd.execute(List.of("opt"))).longValue();
        if (setTtl <= 99000 || setTtl > 100000) throw new RuntimeException("SET EX ignored, PTTL: " + setTtl);

        // A plain SET clears the old TTL
        setCmd.execute(List.of("opt", "v2"));
        assertEquals(-1L, ttlCmd.execute(List.of("opt")));

        assertEquals(RespSimpleString.OK, setCmd.execute(List.of("opt", "v3", "px", "5000")));
        long setPttl = ((Number) pttlCmd.execute(List.of("opt"))).longValue();
        if (setPttl <= 4000 || setPttl > 5000) throw new RuntimeException("SET PX ignored, PTTL: " + setPttl);

        // Failed NX / XX return nil and change nothing
        assertEquals(null, setCmd.execute(List.of("opt", "v4", "NX", "EX", "100")));
        assertEquals("v3", getCmd.execute(List.of("opt")));
        if (((Number) pttlCmd.execute(List.of("opt"))).longValue() > 5000) throw new RuntimeException("Failed NX changed TTL");
        assertEquals(null, setCmd.execute(List.of("absent", "v", "XX")));
        assertEquals(null, getCmd.execute(List.of("absent")));

        // Successful NX / XX, options in any order and case
        assertEquals(RespSimpleString.OK, setCmd.execute(List.of("fresh", "v", "eX", "100", "nx")));
        assertEquals(RespSimpleString.OK, setCmd.execute(List.of("fresh", "w", "Xx")));
        assertEquals("w", getCmd.execute(List.of("fresh")));
        assertEquals(-1L, ttlCmd.execute(List.of("fresh")));

        String badTime = "ERR invalid expire time in 'set' command";
        assertError(badTime, setCmd.execute(List.of("bad", "v", "EX", "0")));
        assertError(badTime, setCmd.execute(List.of("bad", "v", "PX", "-5")));
        assertError(badTime, setCmd.execute(List.of("bad", "v", "EX", String.valueOf(Long.MAX_VALUE))));
        assertError(badTime, setCmd.execute(List.of("bad", "v", "PX", String.valueOf(Long.MAX_VALUE))));
        assertError("ERR value is not an integer or out of range", setCmd.execute(List.of("bad", "v", "EX", "abc")));
        for (List<String> badArgs : List.of(
                List.of("bad", "v", "EX", "10", "PX", "10"),
                List.of("bad", "v", "NX", "XX"),
                List.of("bad", "v", "EX"),
                List.of("bad", "v", "KEEPTTL"),
                List.of("bad", "v", "GET"),
                List.of("bad", "v", "junk"))) {
            assertError("ERR syntax error", setCmd.execute(badArgs));
        }
        assertEquals(null, getCmd.execute(List.of("bad")));

        // 10. Persistence commands (SAVE, BGSAVE)
        System.out.println("Testing SAVE & BGSAVE handlers...");
        setCmd.execute(List.of("saveKey", "saveVal"));
        SaveCommand saveCmd = new SaveCommand(storage, "unit_test_dump.rdb");
        assertEquals(RespSimpleString.OK, saveCmd.execute(List.of()));

        BgsaveCommand bgsaveCmd = new BgsaveCommand(storage, "unit_test_bg_dump.rdb");
        Object bgRes = bgsaveCmd.execute(List.of());
        if (!(bgRes instanceof RespSimpleString) || !((RespSimpleString) bgRes).getValue().contains("Background saving started")) {
            throw new RuntimeException("BGSAVE handler error: " + bgRes);
        }

        Thread.sleep(300); // Allow BGSAVE worker to complete
        new File("unit_test_dump.rdb").delete();
        new File("unit_test_bg_dump.rdb").delete();

        System.out.println("✅ ALL COMMAND HANDLER UNIT TESTS PASSED!");
    }

    private static void assertError(String message, Object actual) {
        if (actual instanceof RespError err && message.equals(err.getMessage())) return;
        throw new RuntimeException("Expected error: " + message + " Got: " + actual);
    }

    private static void assertEquals(Object expected, Object actual) {
        if (expected == null && actual == null) return;
        if (expected != null && actual != null) {
            if (expected instanceof RespSimpleString rss) {
                expected = rss.getValue();
            }
            if (actual instanceof RespSimpleString rss) {
                actual = rss.getValue();
            }
            if (expected.equals(actual)) return;
            if (expected instanceof Number && actual instanceof Number) {
                if (((Number) expected).longValue() == ((Number) actual).longValue()) return;
            }
        }
        throw new RuntimeException("Assertion failed! Expected: " + expected + " Got: " + actual);
    }
}
