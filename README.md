# Radish — Redis-Compatible In-Memory Server in Java

A fast, lightweight, RESP-compatible in-memory Redis server built entirely in Java from scratch — no external dependencies. Connect to it with `redis-cli` or any standard Redis client.

---

## 🚀 Quick Start

See [COMMANDS.md](COMMANDS.md) for the full list of supported commands (Strings, Lists, Hashes, Sets, Sorted Sets, Pub/Sub, Transactions, etc.).

### Prerequisites
- Java 17+

## Performance & Benchmarks

Radish uses a non-blocking Java NIO architecture built on `Selector`, `ServerSocketChannel`, and `ByteBuffer`, following an event-driven design similar to Redis. This allows a single event loop to efficiently handle many concurrent client connections while minimizing thread context-switching overhead.

Benchmarks were executed locally using:

```bash
redis-benchmark -c 50 -n 100000 -q
```

| Command |     Throughput | Median Latency (p50) |
| ------- | -------------: | -------------------: |
| PING    | ~151,000 req/s |             0.151 ms |
| SET     | ~144,000 req/s |             0.151 ms |
| GET     | ~175,000 req/s |             0.151 ms |
| HSET    | ~164,000 req/s |             0.151 ms |
| LPUSH   | ~159,000 req/s |             0.151 ms |

**Benchmark Configuration**
* Localhost benchmark
* 50 concurrent clients
* 100,000 total requests
* **Full Features Enabled**: `everysec` AOF Background Sync, Probabilistic Expiry, and Approximated LRU.
* Java NIO event loop

### Memory & System Footprint

| Metric | Value |
|---------|------:|
| Concurrent Clients | 50 |
| Requests | 100,000 |
| Peak Memory | ~24 MB |
| Average Latency | 0.17 ms |
| Median Latency | 0.15 ms |
| Throughput | ~165,000 req/s |

### Comparison with Redis

Benchmarks performed on the same machine to contrast Radish (Pure Java) against the industry-standard Redis (C).

| Metric | Radish | Redis |
|---------|-------:|------:|
| PING | 151k req/s | 210k req/s |
| GET | 175k req/s | 220k req/s |
| SET | 144k req/s | 205k req/s |

> While Redis remains faster due to its highly optimized C implementation, Radish demonstrates comparable architecture and achieves extremely high throughput using pure Java and Java NIO, even with full disk durability and memory eviction enabled.

### Build & Run
```bash
rm -rf out && mkdir -p out
find src -name "*.java" | xargs javac -d out

# Start the server (runs on port 6379, dashboard on 6380)
java -cp out com.radish.Main

# In a new terminal, start the custom interactive CLI
java -cp out com.radish.Main cli
```

---

## 💻 Custom CLI

Radish comes with a built-in interactive CLI client featuring:
- **Colorized Formatting**: Arrays, integers, strings, and errors are color-coded for readability.
- **Session History**: Type `history` to view past commands, and `!N` to re-execute them.
- **Watch Mode**: `watch 2 DBSIZE` clears the screen and runs the command every 2 seconds.

---

## 🏗️ Architecture

![Radish Architecture](arch.png)

### Layer Breakdown
1. **TCP Server (`server/`)** — `RadishServer` runs the single-threaded `Selector`. `NioSession` manages non-blocking byte buffers per client.
2. **RESP Protocol (`protocol/`)** — `RespParser` handles partial TCP frames statelessly. `RespEncoder` maps Java types → wire format.
3. **Command Dispatcher (`command/`)** — Routes command names to `CommandHandler` implementations.
4. **Storage Engine (`storage/`)** — `InMemoryStorage` backed by `ConcurrentHashMap`. Implements **Approximated LRU** by sampling 5 keys when `maxKeys` is exceeded.
5. **Persistence (`persistence/`)** — `AofWriter` uses a Producer-Consumer queue with an `everysec` fsync policy. `BGREWRITEAOF` provides lock-free compaction.
6. **Expiry** — Passive (deleted on read) + Active (`ActiveExpiryDaemon` probabilistically samples 20 keys every interval).
7. **Transactions (`transaction/`)** — Per-client `TransactionState` queues commands between MULTI and EXEC.
8. **Pub/Sub (`pubsub/`)** — `PubSubManager` manages channel → listener subscriptions.
9. **HTTP Admin API (`http/`)** — Zero-dependency embedded HTTP server on port 6380.

---



## 🌐 HTTP Admin API & Dashboard

Running on **port 6380** while the server is active.

### Live Web Dashboard
Simply open **http://localhost:6380** in your browser to view the real-time, glassmorphism-styled dashboard showing server statistics, memory usage, and keyspace contents.

### JSON API Endpoints
| Endpoint | Response |
|---|---|
| `GET /keys` | `{"keys":["user","tags"],"count":2}` |
| `GET /stats` | Server uptime, version, key count, memory |
| `GET /memory` | JVM memory usage in bytes and MB |
| `GET /clients` | Number of active client connections |

```bash
curl http://localhost:6380/keys
curl http://localhost:6380/stats
curl http://localhost:6380/memory
curl http://localhost:6380/clients
```

---

## 💾 AOF Persistence

Radish appends mutating commands to an in-memory queue. A background thread writes these to `radish.aof` using an `everysec` `fsync` policy, guaranteeing high throughput with strong durability.

```bash
# After writing some keys, restart the server — data survives:
redis-cli SET mykey "hello"
# ...restart server...
redis-cli GET mykey
# "hello"
```

To compact the append-only log, you can manually trigger a rewrite:
```bash
redis-cli BGREWRITEAOF
# "Background append only file rewriting started"
```

AOF can be disabled in `ServerConfig.java`:
```java
config.setAofEnabled(false);
```

---

## 🗺️ Project Structure

```
src/main/java/com/radish/
├── Main.java
├── config/
│   └── ServerConfig.java          # Port, AOF, expiry, HTTP config
├── server/
│   ├── RadishServer.java          # NIO Selector Event Loop
│   ├── NioSession.java            # Non-blocking stateful connection buffers
│   ├── ConnectionManager.java     # Tracks active connections
│   └── ActiveExpiryDaemon.java    # Probabilistic background sweeper
├── protocol/
│   ├── RespParser.java            # RESP array + inline command parser
│   ├── RespEncoder.java           # Java→RESP wire format
│   ├── RespCommand.java           # Parsed command DTO
│   ├── RespSimpleString.java      # +OK, +PONG wrappers
│   ├── RespError.java             # -ERR wrappers
│   └── RespType.java              # Type enum
├── command/                       # One class per command
│   ├── CommandDispatcher.java     # Routes + AOF write-through
│   ├── CommandHandler.java        # Interface
│   ├── PingCommand.java           # PING
│   ├── SetCommand.java            # SET
│   ├── GetCommand.java            # GET
│   ├── DelCommand.java            # DEL
│   ├── IncrCommand.java           # INCR
│   ├── DecrCommand.java           # DECR
│   ├── LpushCommand.java          # LPUSH
│   ├── LpopCommand.java           # LPOP
│   ├── LrangeCommand.java         # LRANGE
│   ├── HsetCommand.java           # HSET
│   ├── HgetCommand.java           # HGET
│   ├── ExpireCommand.java         # EXPIRE
│   ├── TtlCommand.java            # TTL
│   ├── ExistsCommand.java         # EXISTS
│   ├── TypeCommand.java           # TYPE
│   ├── KeysCommand.java           # KEYS
│   ├── FlushAllCommand.java       # FLUSHALL
│   ├── DbSizeCommand.java         # DBSIZE
│   ├── InfoCommand.java           # INFO
│   ├── BgRewriteAofCommand.java   # BGREWRITEAOF
│   ├── SaddCommand.java           # SADD
│   ├── SremCommand.java           # SREM
│   ├── SmembersCommand.java       # SMEMBERS
│   ├── ZaddCommand.java           # ZADD
│   ├── ZrangeCommand.java         # ZRANGE
│   ├── ZremCommand.java           # ZREM
│   ├── PublishCommand.java        # PUBLISH
│   ├── SubscribeCommand.java      # SUBSCRIBE
│   └── UnsubscribeCommand.java    # UNSUBSCRIBE
├── storage/
│   ├── StorageEngine.java         # Interface
│   ├── InMemoryStorage.java       # ConcurrentHashMap implementation
│   ├── Entry.java                 # Value + expiry wrapper
│   ├── SortedSetEntry.java        # Score+member for ZADD
│   └── ValueType.java             # STRING | LIST | HASH | SET | ZSET
├── transaction/
│   └── TransactionState.java      # MULTI/EXEC queue per client
├── pubsub/
│   └── PubSubManager.java         # Channel→listener subscriptions
├── persistence/
│   ├── AofWriter.java             # Background Queue + everysec fsync
│   └── AofLoader.java             # MappedByteBuffer AOF replay on startup
├── http/
│   └── AdminHttpServer.java       # Embedded JSON API on port 6380
└── utils/
    └── TimeCache.java             # Low-latency cached unixtime
```