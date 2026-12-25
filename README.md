# Radish

A Redis-compatible in-memory server written from scratch in Java, using only the JDK.

[Demo video](#demo) · [Supported commands](docs/COMMANDS.md) · [Architecture](docs/architecture.md) · [Design decisions](docs/design_decisions.md)

![Radish, a Redis-compatible server written in Java, answering redis-cli commands](docs/cover.png)

## Demo

https://github.com/user-attachments/assets/c93cd7f0-3f01-49e1-ba22-120b0a2e9a7a

## What is inside

- **Speaks RESP2 and RESP3.** `redis-cli` works against it, and `HELLO 3` switches a connection to RESP3 types.
- **One Java NIO event loop** serves every client. A background thread writes the append-only file (AOF), so commands do not wait on the disk.
- **More than 35 commands:** strings, lists, hashes, sets, sorted sets, pub/sub and transactions with `WATCH`.
- **Persistence and replication:** AOF with `BGREWRITEAOF`, RDB snapshots with `SAVE` and `BGSAVE`, and `REPLICAOF` with a full resync.
- **No third-party dependencies**, with its own CLI and a web dashboard.

## How it works

![Radish architecture: clients, the NIO event loop, command dispatcher, storage and persistence](arch.png)

## Quick start

You need Java 17 or newer.

```bash
git clone https://github.com/Sarcastic-Soul/Radish.git
cd Radish
rm -rf out && mkdir -p out
find src -name "*.java" | xargs javac -d out

# Start the server with radish.conf (port 6379, dashboard on 6380)
java -cp out com.radish.Main radish.conf

# In a second terminal, use redis-cli or the built-in CLI
java -cp out com.radish.Main cli
```

With Docker:

```bash
docker compose up --build radish-master
```

Run a test suite (each file in `src/main/java/com/radish/test` has its own `main`):

```bash
java -cp out com.radish.test.RespParserUnitTest
```

## Performance

One local run of `redis-benchmark -c 50 -n 100000 -q` with AOF set to `everysec`. The raw output is not stored in the repository, and results depend heavily on the machine.

| Command | Radish (Java) | p50 latency | Redis (C), same machine |
| ------- | ------------: | ----------: | ----------------------: |
| PING    | ~151,000 req/s | 0.151 ms | ~210,000 req/s |
| SET     | ~144,000 req/s | 0.151 ms | ~205,000 req/s |
| GET     | ~175,000 req/s | 0.151 ms | ~220,000 req/s |
| HSET    | ~164,000 req/s | 0.151 ms | |
| LPUSH   | ~159,000 req/s | 0.151 ms | |

## Known limits

- `SET` supports `EX`, `PX`, `NX` and `XX`. Other options, such as `KEEPTTL`, return an error.
- After a restart with AOF on, a key with a time to live starts its full countdown again.
- On restart the server loads the RDB snapshot and then replays the whole AOF. If both exist, commands such as `INCR` and `LPUSH` can be applied twice.
- A replica drops its link after 30 seconds without writes from the leader.
- The TLS settings in the config file are read but TLS is not implemented.

## Replication

Start a second server from its own folder, so the two do not share data files, then point it at the first:

```bash
mkdir -p replica && cd replica
java -cp ../out com.radish.Main 6390

# in another terminal
redis-cli -p 6390 REPLICAOF 127.0.0.1 6379
redis-cli -p 6390 REPLICAOF NO ONE     # back to a standalone server
```

The follower sends `PSYNC`, the leader sends a snapshot, and later write commands are streamed to the follower.

## Persistence

- **RDB** (`SAVE`, `BGSAVE`): a compact binary snapshot in `dump.rdb`, with type tags and millisecond expiry times. `BGSAVE` runs on a background thread.
- **AOF** (`radish.aof`): write commands are queued for a background writer that syncs to disk every second. `BGREWRITEAOF` compacts the file.

## RESP3

After `HELLO 3` the server replies with RESP3 types: map, set, double, boolean, null and push. Other connections get RESP2.

## Built-in CLI

- Colored output for arrays, integers, strings and errors
- `history` shows past commands and `!N` runs one again
- `watch 2 DBSIZE` reruns a command every 2 seconds

## Web dashboard

While the server runs, open `http://localhost:6380` for server statistics, memory use and the stored keys.

<details>
<summary>Project structure</summary>

```
src/main/java/com/radish/
├── Main.java                      # Server & CLI entry point
├── config/
│   ├── ServerConfig.java          # Configuration properties
│   └── ConfigFileParser.java      # redis.conf style parser
├── server/
│   ├── RadishServer.java          # NIO Selector Event Loop
│   ├── NioSession.java            # Non-blocking stateful connection buffers
│   ├── ConnectionManager.java     # Active connections tracker
│   └── ActiveExpiryDaemon.java    # Probabilistic background sweeper
├── replication/
│   └── ReplicationManager.java    # Leader/Replica state, RDB stream & broadcast
├── protocol/
│   ├── RespParser.java            # RESP2/RESP3 zero-copy parser with ProtocolException
│   ├── RespEncoder.java           # Dual-mode RESP2/RESP3 wire encoder
│   ├── RespCommand.java           # Parsed command DTO
│   ├── RespMap.java               # RESP3 Map wrapper (%)
│   ├── RespSet.java               # RESP3 Set wrapper (~)
│   └── RespPush.java              # RESP3 Push wrapper (>)
├── command/                       # Command Handlers
│   ├── CommandDispatcher.java     # Routing, AOF write-through & replication streaming
│   ├── ReplicaOfCommand.java      # REPLICAOF / SLAVEOF
│   ├── PsyncCommand.java          # PSYNC / SYNC
│   ├── HelloCommand.java          # HELLO (RESP3 negotiation)
│   ├── SaveCommand.java           # SAVE
│   ├── BgsaveCommand.java         # BGSAVE
│   └── ...                        # (35+ command handlers)
├── persistence/
│   ├── RdbWriter.java             # Binary snapshot serializer
│   ├── RdbLoader.java             # Binary snapshot deserializer
│   ├── AofWriter.java             # Background AOF queue + fsync
│   └── AofLoader.java             # MappedByteBuffer AOF replay
├── storage/
│   ├── InMemoryStorage.java       # ConcurrentHashMap engine + SCAN + WATCH touch
│   └── ScanResult.java            # SCAN cursor pagination DTO
├── transaction/
│   ├── TransactionState.java      # MULTI/EXEC/WATCH transaction state
│   └── WatchManager.java          # Optimistic key locking manager
├── test/                          # Comprehensive Test Suites
│   ├── RespParserUnitTest.java    # Parser unit tests
│   ├── CommandHandlerUnitTest.java# Isolated handler unit tests
│   ├── ConfigFileParserTest.java  # Config file tests
│   ├── FuzzTest.java              # 150,000+ fuzzing & bit-flip iterations
│   ├── Resp3Test.java             # RESP3 protocol tests
│   ├── ReplicationTest.java       # Leader-Follower integration tests
│   ├── RdbPersistenceTest.java    # RDB persistence tests
│   ├── ConcurrencyTest.java       # Multi-threaded safety tests
│   └── StressTest.java            # High-throughput benchmark suite
└── http/
    └── AdminHttpServer.java       # Embedded JSON API & Web Dashboard on port 6380
```

</details>
