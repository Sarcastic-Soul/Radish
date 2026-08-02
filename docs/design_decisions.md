# System Design Decisions & Architecture Trade-offs

This document outlines the core architectural choices, trade-offs, and design rationale behind **Radish**, comparing its JVM-based non-blocking design with official C-Redis internals.

---

## 1. Threading & Concurrency Model

### C-Redis Architecture
Official C-Redis uses a single-threaded event loop powered by OS multiplexing APIs (`epoll` on Linux, `kqueue` on macOS). Command execution is strictly single-threaded, eliminating data race conditions and concurrency locks on the primary key-space dictionary (`dict.c`).

### Radish Architecture
Radish utilizes a **Java NIO Selector Event Loop** for non-blocking network socket I/O, coupled with a concurrent storage engine (`InMemoryStorage`).

#### Design Rationale & Trade-offs
- **`ConcurrentHashMap` vs Custom Hash Table**:
  - *Choice*: `java.util.concurrent.ConcurrentHashMap` for key storage.
  - *Why*: Provides lock-free reads and fine-grained bucket-level striping (lock-free CAS operations on table bins, synchronized locks on bin heads). This allows concurrent background tasks (like `BGSAVE`, active expiry scanning, and Admin API telemetry) to execute alongside incoming NIO command threads without blocking main client traffic.
  - *Trade-off*: Higher JVM object header memory overhead per key-value entry (approx. 24–32 bytes per Node/Map entry) compared to C-Redis packed `dictEntry` structs.

---

## 2. Key Eviction & Expiration Strategy

### Passive vs Active Expiry
Radish implements a **hybrid two-tier expiration system**:
1. **Passive Expiry (Lazy Evaluation)**:
   - Evaluated on key lookup (`get()`, `hget()`, `exists()`).
   - If `System.currentTimeMillis() > expireAtMs`, the key is removed immediately, and `null` is returned.
2. **Active Expiry Daemon (`ActiveExpiryDaemon.java`)**:
   - Runs on a background daemon thread every 10 seconds.
   - **Probabilistic Sampling Algorithm**: Samples 20 random keys with expiries per cycle. If > 25% of sampled keys are expired, it immediately loops to purge remaining expired keys before sleeping.
   - *Why Probabilistic?* Prevents $O(N)$ full table scans that would stall the server when managing millions of keys.

### Eviction Policy (LRU)
- **Exact LRU**: Tracked via access order when `maxKeys` is set.
- *Trade-off vs Redis*: C-Redis uses a 24-bit sampled LRU field inside `robj` to save memory. Radish leverages JVM reference structures for deterministic eviction when strict key bounds are enforced.

---

## 3. Persistence Architecture (AOF & RDB)

Radish supports dual-tier persistence matching Redis persistence guarantees:

```
                      ┌──────────────────────┐
                      │    Incoming Write    │
                      └──────────┬───────────┘
                                 │
                 ┌───────────────┴───────────────┐
                 ▼                               ▼
       ┌──────────────────┐            ┌──────────────────┐
       │ Memory Storage   │            │ AOF Write-through│
       └──────────────────┘            └──────────────────┘
                 │
                 ▼ (SAVE / BGSAVE)
       ┌──────────────────┐
       │   dump.rdb       │  (Binary Compact Snapshot)
       └──────────────────┘
```

1. **Append-Only File (AOF)**:
   - Synchronous write-through appending for every state-mutating command (`SET`, `INCR`, `LPUSH`, `DEL`).
   - Background rewrite engine (`BGREWRITEAOF`) compacts key history into a minimal set of reconstruction commands.
2. **RDB Snapshotting (`RdbWriter` / `RdbLoader`)**:
   - Binary serialization starting with `RADISH0001` magic bytes.
   - Custom binary type markers (`0x01` String, `0x02` List, `0x03` Hash, `0x04` Set, `0x05` ZSet, `0xFC` 8-byte millisecond expiration tags).
   - Atomic replacement: `BGSAVE` writes to `dump.rdb.tmp` and renames atomically to `dump.rdb` upon completion.
3. **Hybrid Boot Loading**:
   - On server startup, `RadishServer` first loads the binary `dump.rdb` baseline, then replays remaining delta commands from `radish.aof`.

---

## 4. Leader-Follower Replication (`REPLICAOF`)

### Protocol Handshake & Resync Flow
When a follower issues `REPLICAOF <master_host> <master_port>`:

```
Follower                                                 Leader
   │                                                        │
   ├── PING ───────────────────────────────────────────────►│
   │◄── +PONG ──────────────────────────────────────────────┤
   │                                                        │
   ├── REPLCONF listening-port 6390 ───────────────────────►│
   │◄── +OK ────────────────────────────────────────────────┤
   │                                                        │
   ├── PSYNC ? -1 ─────────────────────────────────────────►│
   │◄── +FULLRESYNC <run_id> 0 ─────────────────────────────┤
   │◄── $<rdb_length>\r\n<rdb_binary_bytes> ────────────────┤ (Binary Full Resync)
   │                                                        │
   │ [Flushes local state & loads RDB snapshot]             │
   │                                                        │
   │◄── Live Command Stream (SET, INCR, LPUSH...) ──────────┤ (Non-blocking NIO Stream)
```

#### Design Rationale & Trade-offs
- **Non-blocking Socket Streaming**:
  - The Leader maintains a concurrent `Set<SocketChannel>` of registered replicas.
  - When mutating write commands complete, `ReplicationManager.broadcast(command)` writes pre-encoded RESP bytes directly to replica non-blocking socket channels.
- **Full Resync via In-Memory RDB Stream**:
  - *Trade-off*: Currently performs Full Resync on initial connection. In production, Redis uses a circular `repl_backlog_buffer` for partial resync after short disconnects.

---

## 5. RESP2 & RESP3 Parser Resilience

### Non-blocking Buffer Management
- **Zero-Copy Parser (`RespParser.java`)**: Operates directly on Java NIO `ByteBuffer`.
- **Disambiguating Incomplete Frames vs Syntax Errors**:
  - Returning `null` signals that the TCP socket frame is incomplete (waits for more bytes without advancing buffer position).
  - Throwing `ProtocolException` signals unrecoverable syntax corruption (e.g. `*abc\r\n` or bulk size > 512MB).
- **Error Recovery**: `NioSession` catches `ProtocolException`, emits `-ERR Protocol error...`, and clears the corrupt input buffer to prevent event loop freezes.

---

## 6. JVM vs C Execution Summary

| Feature Area | Redis (C Internal) | Radish (Java NIO Design) | Rationale / Trade-off |
| :--- | :--- | :--- | :--- |
| **I/O Multiplexing** | Native `epoll` / `kqueue` | Java NIO `Selector` | Cross-platform abstraction via Java NIO. |
| **Dictionary** | `dict.c` (custom hash table) | `ConcurrentHashMap` | Concurrent thread-safe reads for admin/replication tasks. |
| **Persistence** | `fork()` COW for `BGSAVE` | Multi-threaded background tasks | Eliminates Linux process fork overhead on large JVM heaps. |
| **Replication** | Full + Partial (`repl_backlog`) | Full Resync RDB + NIO Streaming | Clean, robust portfolio feature implementation. |
| **Protocol** | RESP2 & RESP3 | RESP2 & RESP3 (`HELLO 3`) | Native RESP3 Map, Set, Double, Boolean support. |
