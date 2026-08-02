package com.radish.storage;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.radish.transaction.WatchManager;

/**
 * Thread-safe in-memory implementation of {@link StorageEngine}.
 *
 * <p>Backed by a {@link ConcurrentHashMap}. Supports both passive expiry (on access)
 * and active expiry via the {@link #purgeExpired()} method called by a background thread.
 */
public class InMemoryStorage implements StorageEngine {

    private final ConcurrentHashMap<String, Entry> store = new ConcurrentHashMap<>();
    private final AtomicLong commandCount = new AtomicLong(0);
    private final long startTimeMillis = System.currentTimeMillis();
    private final int maxKeys;
    private Iterator<Map.Entry<String, Entry>> evictionScanner = null;
    private WatchManager watchManager;

    public InMemoryStorage() {
        this(-1);
    }

    public InMemoryStorage(int maxKeys) {
        this.maxKeys = maxKeys;
    }

    public void setWatchManager(WatchManager watchManager) {
        this.watchManager = watchManager;
    }

    public WatchManager getWatchManager() {
        return watchManager;
    }

    private void touch(String key) {
        if (watchManager != null && key != null) {
            watchManager.touch(key);
        }
    }

    // ── Internal helpers ───────────────────────────────────────────

    private void evictLruIfNeeded() {
        if (maxKeys <= 0) return;
        
        // If we exceed maxKeys, approximate LRU by sampling 5 keys
        // as we scan incrementally across the database.
        while (store.size() > maxKeys) {
            if (evictionScanner == null || !evictionScanner.hasNext()) {
                evictionScanner = store.entrySet().iterator();
            }
            
            String lruKey = null;
            long oldestTime = Long.MAX_VALUE;
            
            for (int i = 0; i < 5 && evictionScanner.hasNext(); i++) {
                Map.Entry<String, Entry> e = evictionScanner.next();
                long accessTime = e.getValue().getLastAccessTime();
                if (accessTime < oldestTime) {
                    oldestTime = accessTime;
                    lruKey = e.getKey();
                }
            }
            
            if (lruKey != null) {
                store.remove(lruKey);
            } else {
                break; // No more elements
            }
        }
    }

    public ConcurrentHashMap<String, Entry> getRawStore() {
        return store;
    }

    /**
     * Returns the entry for the key, or {@code null} if missing or expired (passive expiry).
     */
    private Entry getEntry(String key) {
        Entry entry = store.get(key);
        if (entry == null) return null;
        if (entry.isExpired()) {
            store.remove(key);
            return null;
        }
        return entry;
    }

    private Iterator<Map.Entry<String, Entry>> expiryScanner = null;

    /** 
     * Scans a small batch of keys for expiry (Incremental Scan).
     * This replaces the O(N) full-table sweep, preventing server freezes.
     * 
     * @param batchSize the maximum number of keys to check in this tick.
     * @return the number of keys that were actually expired and removed.
     */
    public int scanAndPurge(int batchSize) {
        if (store.isEmpty()) return 0;
        
        if (expiryScanner == null || !expiryScanner.hasNext()) {
            expiryScanner = store.entrySet().iterator();
        }

        int expiredCount = 0;
        int checkedCount = 0;

        while (expiryScanner.hasNext() && checkedCount < batchSize) {
            Map.Entry<String, Entry> e = expiryScanner.next();
            checkedCount++;
            
            if (e.getValue().isExpired()) {
                store.remove(e.getKey());
                expiredCount++;
            }
        }
        
        return expiredCount;
    }

    public void incrementCommandCount() {
        commandCount.incrementAndGet();
    }

    // ── String operations ──────────────────────────────────────────

    @Override
    public void set(String key, String value) {
        store.put(key, new Entry(value));
        touch(key);
        evictLruIfNeeded();
    }

    @Override
    public boolean setnx(String key, String value) {
        Entry existing = getEntry(key);
        if (existing != null) {
            return false;
        }
        store.put(key, new Entry(value));
        touch(key);
        evictLruIfNeeded();
        return true;
    }

    @Override
    public void setex(String key, long seconds, String value) {
        Entry entry = new Entry(value);
        entry.setExpiryTimeMillis(System.currentTimeMillis() + (seconds * 1000));
        store.put(key, entry);
        touch(key);
        evictLruIfNeeded();
    }

    @Override
    public void psetex(String key, long milliseconds, String value) {
        Entry entry = new Entry(value);
        entry.setExpiryTimeMillis(System.currentTimeMillis() + milliseconds);
        store.put(key, entry);
        touch(key);
        evictLruIfNeeded();
    }

    @Override
    public String getset(String key, String value) {
        String oldVal = get(key);
        store.put(key, new Entry(value));
        touch(key);
        evictLruIfNeeded();
        return oldVal;
    }

    @Override
    public String get(String key) {
        Entry entry = getEntry(key);
        if (entry == null) return null;
        Object value = entry.getValue();
        if (value == null) return null;
        if (!(value instanceof String)) {
            throw new ClassCastException("WRONGTYPE Operation against a key holding the wrong kind of value");
        }
        return (String) value;
    }

    @Override
    public boolean delete(String key) {
        boolean removed = store.remove(key) != null;
        if (removed) touch(key);
        return removed;
    }

    // ── Integer operations ─────────────────────────────────────────

    @Override
    public long incr(String key) {
        return incrBy(key, 1);
    }

    @Override
    public long decr(String key) {
        return incrBy(key, -1);
    }

    private long incrBy(String key, long delta) {
        Entry[] result = new Entry[1];
        store.compute(key, (k, existing) -> {
            if (existing != null && !existing.isExpired()) {
                long current = Long.parseLong(existing.getValue().toString());
                long newValue = current + delta;
                existing.setValue(String.valueOf(newValue));
                result[0] = existing;
                return existing;
            }
            Entry entry = new Entry(String.valueOf(delta));
            result[0] = entry;
            return entry;
        });
        evictLruIfNeeded();
        return Long.parseLong(result[0].getValue().toString());
    }

    // ── List operations ────────────────────────────────────────────

    @Override
    @SuppressWarnings("unchecked")
    public long lpush(String key, List<String> values) {
        store.compute(key, (k, existing) -> {
            LinkedList<String> list;
            if (existing != null && !existing.isExpired()) {
                Object val = existing.getValue();
                if (!(val instanceof LinkedList)) {
                    throw new ClassCastException("WRONGTYPE Operation against a key holding the wrong kind of value");
                }
                list = (LinkedList<String>) val;
            } else {
                list = new LinkedList<>();
                existing = new Entry(list);
            }
            for (String v : values) list.addFirst(v);
            existing.setValue(list);
            return existing;
        });
        evictLruIfNeeded();
        Entry entry = store.get(key);
        return ((LinkedList<?>) entry.getValue()).size();
    }

    @Override
    @SuppressWarnings("unchecked")
    public String lpop(String key) {
        String[] result = new String[1];
        store.computeIfPresent(key, (k, existing) -> {
            if (existing.isExpired()) return null;
            Object val = existing.getValue();
            if (!(val instanceof LinkedList)) {
                throw new ClassCastException("WRONGTYPE Operation against a key holding the wrong kind of value");
            }
            LinkedList<String> list = (LinkedList<String>) val;
            if (list.isEmpty()) { result[0] = null; return null; }
            result[0] = list.removeFirst();
            return list.isEmpty() ? null : existing;
        });
        return result[0];
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<String> lrange(String key, int start, int stop) {
        Entry entry = getEntry(key);
        if (entry == null) return Collections.emptyList();
        Object val = entry.getValue();
        if (!(val instanceof LinkedList)) {
            throw new ClassCastException("WRONGTYPE Operation against a key holding the wrong kind of value");
        }
        LinkedList<String> list = (LinkedList<String>) val;
        int size = list.size();
        if (start < 0) start = Math.max(0, size + start);
        if (stop < 0)  stop  = size + stop;
        if (stop >= size) stop = size - 1;
        if (start > stop || start >= size) return Collections.emptyList();
        return new ArrayList<>(list.subList(start, stop + 1));
    }

    // ── Hash operations ────────────────────────────────────────────

    @Override
    @SuppressWarnings("unchecked")
    public int hset(String key, String field, String value) {
        int[] result = new int[1];
        store.compute(key, (k, existing) -> {
            ConcurrentHashMap<String, String> hash;
            if (existing != null && !existing.isExpired()) {
                Object val = existing.getValue();
                if (!(val instanceof ConcurrentHashMap)) {
                    throw new ClassCastException("WRONGTYPE Operation against a key holding the wrong kind of value");
                }
                hash = (ConcurrentHashMap<String, String>) val;
            } else {
                hash = new ConcurrentHashMap<>();
                existing = new Entry(hash);
            }
            result[0] = hash.containsKey(field) ? 0 : 1;
            hash.put(field, value);
            existing.setValue(hash);
            return existing;
        });
        evictLruIfNeeded();
        return result[0];
    }

    @Override
    @SuppressWarnings("unchecked")
    public String hget(String key, String field) {
        Entry entry = getEntry(key);
        if (entry == null) return null;
        Object val = entry.getValue();
        if (!(val instanceof ConcurrentHashMap)) {
            throw new ClassCastException("WRONGTYPE Operation against a key holding the wrong kind of value");
        }
        return ((ConcurrentHashMap<String, String>) val).get(field);
    }

    // ── Set operations ─────────────────────────────────────────────

    @Override
    @SuppressWarnings("unchecked")
    public int sadd(String key, List<String> members) {
        int[] result = new int[1];
        store.compute(key, (k, existing) -> {
            Set<String> set;
            if (existing != null && !existing.isExpired()) {
                Object val = existing.getValue();
                if (!(val instanceof HashSet)) {
                    throw new ClassCastException("WRONGTYPE Operation against a key holding the wrong kind of value");
                }
                set = (Set<String>) val;
            } else {
                set = new HashSet<>();
                existing = new Entry(set);
            }
            for (String m : members) {
                if (set.add(m)) result[0]++;
            }
            existing.setValue(set);
            return existing;
        });
        evictLruIfNeeded();
        return result[0];
    }

    @Override
    @SuppressWarnings("unchecked")
    public int srem(String key, List<String> members) {
        int[] result = new int[1];
        store.computeIfPresent(key, (k, existing) -> {
            if (existing.isExpired()) return null;
            Object val = existing.getValue();
            if (!(val instanceof HashSet)) {
                throw new ClassCastException("WRONGTYPE Operation against a key holding the wrong kind of value");
            }
            Set<String> set = (Set<String>) val;
            for (String m : members) {
                if (set.remove(m)) result[0]++;
            }
            return set.isEmpty() ? null : existing;
        });
        return result[0];
    }

    @Override
    @SuppressWarnings("unchecked")
    public Set<String> smembers(String key) {
        Entry entry = getEntry(key);
        if (entry == null) return Collections.emptySet();
        Object val = entry.getValue();
        if (!(val instanceof HashSet)) {
            throw new ClassCastException("WRONGTYPE Operation against a key holding the wrong kind of value");
        }
        return Collections.unmodifiableSet((Set<String>) val);
    }

    // ── Sorted Set operations ──────────────────────────────────────

    @Override
    @SuppressWarnings("unchecked")
    public int zadd(String key, double score, String member) {
        int[] result = new int[1];
        store.compute(key, (k, existing) -> {
            // zset stored as: Map<member,score> + TreeSet<SortedSetEntry> for ordering
            ZSetData zset;
            if (existing != null && !existing.isExpired()) {
                Object val = existing.getValue();
                if (!(val instanceof ZSetData)) {
                    throw new ClassCastException("WRONGTYPE Operation against a key holding the wrong kind of value");
                }
                zset = (ZSetData) val;
            } else {
                zset = new ZSetData();
                existing = new Entry(zset);
            }
            result[0] = zset.add(member, score);
            return existing;
        });
        evictLruIfNeeded();
        return result[0];
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<String> zrange(String key, int start, int stop) {
        Entry entry = getEntry(key);
        if (entry == null) return Collections.emptyList();
        Object val = entry.getValue();
        if (!(val instanceof ZSetData)) {
            throw new ClassCastException("WRONGTYPE Operation against a key holding the wrong kind of value");
        }
        return ((ZSetData) val).range(start, stop);
    }

    @Override
    @SuppressWarnings("unchecked")
    public int zrem(String key, String member) {
        int[] result = new int[1];
        store.computeIfPresent(key, (k, existing) -> {
            if (existing.isExpired()) return null;
            Object val = existing.getValue();
            if (!(val instanceof ZSetData)) {
                throw new ClassCastException("WRONGTYPE Operation against a key holding the wrong kind of value");
            }
            result[0] = ((ZSetData) val).remove(member);
            return existing;
        });
        return result[0];
    }

    // ── Expiry operations ──────────────────────────────────────────

    @Override
    public boolean expire(String key, long seconds) {
        return pexpire(key, seconds * 1000);
    }

    @Override
    public boolean expireAt(String key, long unixTimeSeconds) {
        return pexpireAt(key, unixTimeSeconds * 1000);
    }

    @Override
    public boolean pexpire(String key, long milliseconds) {
        return pexpireAt(key, System.currentTimeMillis() + milliseconds);
    }

    @Override
    public boolean pexpireAt(String key, long unixTimeMillis) {
        Entry entry = getEntry(key);
        if (entry == null) return false;
        entry.setExpiryTimeMillis(unixTimeMillis);
        touch(key);
        return true;
    }

    @Override
    public boolean persist(String key) {
        Entry entry = getEntry(key);
        if (entry == null || !entry.hasExpiry()) return false;
        entry.setExpiryTimeMillis(-1);
        touch(key);
        return true;
    }

    @Override
    public long ttl(String key) {
        Entry entry = store.get(key);
        if (entry == null) return -2;
        if (entry.isExpired()) { store.remove(key); return -2; }
        if (!entry.hasExpiry()) return -1;
        return Math.max((entry.getExpiryTimeMillis() - System.currentTimeMillis()) / 1000, 0);
    }

    @Override
    public long pttl(String key) {
        Entry entry = store.get(key);
        if (entry == null) return -2;
        if (entry.isExpired()) { store.remove(key); return -2; }
        if (!entry.hasExpiry()) return -1;
        return Math.max(entry.getExpiryTimeMillis() - System.currentTimeMillis(), 0);
    }

    // ── Utility operations ─────────────────────────────────────────

    @Override
    public boolean exists(String key) {
        return getEntry(key) != null;
    }

    @Override
    public String type(String key) {
        Entry entry = getEntry(key);
        if (entry == null) return "none";
        Object val = entry.getValue();
        if (val instanceof String)             return "string";
        if (val instanceof LinkedList)         return "list";
        if (val instanceof ConcurrentHashMap)  return "hash";
        if (val instanceof HashSet)            return "set";
        if (val instanceof ZSetData)           return "zset";
        return "none";
    }

    @Override
    public Set<String> keys(String pattern) {
        // Convert glob pattern to regex
        String regex = globToRegex(pattern);
        Pattern compiled = Pattern.compile(regex);
        return store.keySet().stream()
                .filter(k -> {
                    Entry e = store.get(k);
                    return e != null && !e.isExpired();
                })
                .filter(k -> compiled.matcher(k).matches())
                .collect(Collectors.toSet());
    }

    @Override
    public ScanResult scan(long cursor, String matchPattern, int count) {
        if (count <= 0) count = 10;
        String regex = (matchPattern == null || matchPattern.isEmpty() || matchPattern.equals("*"))
                ? ".*" : globToRegex(matchPattern);
        Pattern compiled = Pattern.compile(regex);

        List<String> activeKeys = store.keySet().stream()
                .filter(k -> {
                    Entry e = store.get(k);
                    return e != null && !e.isExpired();
                })
                .sorted()
                .collect(Collectors.toList());

        if (cursor < 0 || cursor >= activeKeys.size()) {
            return new ScanResult(0, Collections.emptyList());
        }

        List<String> matched = new ArrayList<>();
        int startIndex = (int) cursor;
        int nextIndex = startIndex;

        while (nextIndex < activeKeys.size() && matched.size() < count) {
            String key = activeKeys.get(nextIndex);
            if (compiled.matcher(key).matches()) {
                matched.add(key);
            }
            nextIndex++;
        }

        long nextCursor = (nextIndex >= activeKeys.size()) ? 0 : nextIndex;
        return new ScanResult(nextCursor, matched);
    }

    @Override
    public void flushAll() {
        if (watchManager != null) {
            store.keySet().forEach(this::touch);
        }
        store.clear();
    }

    @Override
    public int dbSize() {
        return (int) store.entrySet().stream()
                .filter(e -> !e.getValue().isExpired())
                .count();
    }

    private com.radish.replication.ReplicationManager replicationManager;

    public void setReplicationManager(com.radish.replication.ReplicationManager replicationManager) {
        this.replicationManager = replicationManager;
    }

    @Override
    public Map<String, String> info() {
        long uptimeSeconds = (System.currentTimeMillis() - startTimeMillis) / 1000;
        Map<String, String> stats = new LinkedHashMap<>();
        stats.put("radish_version", "3.0.0");
        stats.put("uptime_in_seconds", String.valueOf(uptimeSeconds));
        stats.put("connected_clients", "N/A");
        stats.put("used_memory_human", formatMemory(Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()));
        stats.put("total_commands_processed", String.valueOf(commandCount.get()));

        if (replicationManager != null) {
            stats.put("role", replicationManager.isMaster() ? "master" : "slave");
            if (replicationManager.isMaster()) {
                stats.put("connected_slaves", String.valueOf(replicationManager.getConnectedReplicasCount()));
            } else {
                stats.put("master_host", replicationManager.getMasterHost());
                stats.put("master_port", String.valueOf(replicationManager.getMasterPort()));
            }
        } else {
            stats.put("role", "master");
            stats.put("connected_slaves", "0");
        }

        stats.put("db0_keys", String.valueOf(dbSize()));
        return stats;
    }

    // ── Private helpers ────────────────────────────────────────────

    private String globToRegex(String glob) {
        StringBuilder sb = new StringBuilder("^");
        for (char c : glob.toCharArray()) {
            switch (c) {
                case '*'  -> sb.append(".*");
                case '?'  -> sb.append(".");
                case '.'  -> sb.append("\\.");
                case '['  -> sb.append("[");
                case ']'  -> sb.append("]");
                default   -> sb.append(Pattern.quote(String.valueOf(c)));
            }
        }
        sb.append("$");
        return sb.toString();
    }

    private String formatMemory(long bytes) {
        if (bytes < 1024) return bytes + "B";
        if (bytes < 1024 * 1024) return String.format("%.1fK", bytes / 1024.0);
        return String.format("%.1fM", bytes / (1024.0 * 1024));
    }

    // ── Inner class: ZSetData ──────────────────────────────────────

    /**
     * Internal data structure for sorted sets.
     * Uses a HashMap for O(1) score lookup and a TreeSet for ordered iteration.
     */
    public static class ZSetData {
        private final Map<String, Double> scores = new HashMap<>();
        private final TreeSet<SortedSetEntry> ordered = new TreeSet<>();

        public int add(String member, double score) {
            boolean isNew = !scores.containsKey(member);
            if (!isNew) {
                // Remove old entry from ordered set before reinserting
                ordered.remove(new SortedSetEntry(member, scores.get(member)));
            }
            scores.put(member, score);
            ordered.add(new SortedSetEntry(member, score));
            return isNew ? 1 : 0;
        }

        public int remove(String member) {
            Double score = scores.remove(member);
            if (score == null) return 0;
            ordered.remove(new SortedSetEntry(member, score));
            return 1;
        }

        public List<String> range(int start, int stop) {
            List<SortedSetEntry> all = new ArrayList<>(ordered);
            int size = all.size();
            if (start < 0) start = Math.max(0, size + start);
            if (stop < 0)  stop  = size + stop;
            if (stop >= size) stop = size - 1;
            if (start > stop || start >= size) return Collections.emptyList();
            return all.subList(start, stop + 1).stream()
                    .map(SortedSetEntry::getMember)
                    .collect(Collectors.toList());
        }

        public Set<SortedSetEntry> getOrderedEntries() {
            return new TreeSet<>(ordered);
        }

        public int size() { return scores.size(); }
    }
}
