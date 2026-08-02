package com.radish.storage;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Abstraction over the key-value store.
 *
 * <p>Phase 3 — adds Sets, Sorted Sets, utility commands, and AOF hooks.
 */
public interface StorageEngine {

    // ── String operations ──────────────────────────────────────────

    void set(String key, String value);

    String get(String key);

    boolean delete(String key);

    // ── Integer operations ─────────────────────────────────────────

    long incr(String key);

    long decr(String key);

    // ── List operations ────────────────────────────────────────────

    long lpush(String key, List<String> values);

    String lpop(String key);

    List<String> lrange(String key, int start, int stop);

    // ── Hash operations ────────────────────────────────────────────

    int hset(String key, String field, String value);

    String hget(String key, String field);

    // ── Set operations ─────────────────────────────────────────────

    /**
     * Adds one or more members to a set. Creates the set if it doesn't exist.
     *
     * @return number of new members added (not counting updates).
     */
    int sadd(String key, List<String> members);

    /**
     * Removes one or more members from a set.
     *
     * @return number of members actually removed.
     */
    int srem(String key, List<String> members);

    /**
     * Returns all members of the set at key.
     *
     * @return set of members, empty if key doesn't exist.
     */
    Set<String> smembers(String key);

    // ── Sorted Set operations ──────────────────────────────────────

    /**
     * Adds member with given score to sorted set. Updates score if member already exists.
     *
     * @return 1 if new member added, 0 if score updated.
     */
    int zadd(String key, double score, String member);

    /**
     * Returns members in the sorted set between startRank and stopRank (0-based, inclusive),
     * ordered by score ascending.
     */
    List<String> zrange(String key, int start, int stop);

    /**
     * Removes a member from the sorted set.
     *
     * @return 1 if removed, 0 if member didn't exist.
     */
    int zrem(String key, String member);

    // ── Extended String operations ─────────────────────────────────

    boolean setnx(String key, String value);

    void setex(String key, long seconds, String value);

    void psetex(String key, long milliseconds, String value);

    String getset(String key, String value);

    // ── Expiry operations ──────────────────────────────────────────

    boolean expire(String key, long seconds);

    boolean expireAt(String key, long unixTimeSeconds);

    boolean pexpire(String key, long milliseconds);

    boolean pexpireAt(String key, long unixTimeMillis);

    boolean persist(String key);

    long ttl(String key);

    long pttl(String key);

    // ── Utility operations ─────────────────────────────────────────

    /** Returns true if the key exists (and is not expired). */
    boolean exists(String key);

    /** Returns the type name of the value at key: string, list, hash, set, zset, or none. */
    String type(String key);

    /** Returns all keys matching the given glob-style pattern. */
    Set<String> keys(String pattern);

    /** Scans active keys starting from cursor matching pattern. */
    ScanResult scan(long cursor, String matchPattern, int count);

    /** Removes all keys from the store. */
    void flushAll();

    /** Returns the total number of keys in the store (excluding expired). */
    int dbSize();

    /** Returns a snapshot of server statistics for the INFO command. */
    Map<String, String> info();
}
