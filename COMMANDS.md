# Radish Command Reference

This document lists all the commands currently supported by the Radish server, an in-memory Redis-compatible key-value store built in Java. Radish uses the standard RESP (REdis Serialization Protocol), meaning these commands are fully compatible with `redis-cli` and standard client libraries.

---

## Keyspace / Utility

| Command | Arguments | Complexity | Description | Return Value |
|---------|-----------|------------|-------------|--------------|
| **PING** | *(none)* | O(1) | Tests the connection to the server. | Simple string `PONG`. |
| **DEL** | `key [key ...]` | O(N) | Removes the specified keys. | Integer (number of keys removed). |
| **EXISTS**| `key [key ...]` | O(N) | Checks if keys exist. | Integer (number of keys found). |
| **TYPE** | `key` | O(1) | Returns the data type of the key. | Simple string (`string`, `list`, `hash`, `set`, `zset`, `none`). |
| **KEYS** | `pattern` | O(N) | Finds keys matching a glob-style pattern (e.g. `*`, `?`). | Array of matching keys. |
| **DBSIZE**| *(none)* | O(1) | Returns the total number of keys in the database. | Integer. |
| **INFO** | *(none)* | O(1) | Returns information and statistics about the server. | Bulk string (formatted text). |
| **FLUSHALL**| *(none)*| O(N) | Deletes all keys from all databases. | Simple string `OK`. |
| **BGREWRITEAOF**| *(none)*| O(1) | Asynchronously rewrites the AOF to compress the command log. | Simple string `Background append only file rewriting started`. |

---

## Expiry (TTL)

| Command | Arguments | Complexity | Description | Return Value |
|---------|-----------|------------|-------------|--------------|
| **EXPIRE**| `key seconds` | O(1) | Sets a timeout on key. After the timeout, the key will automatically be deleted. | Integer (`1` if timeout set, `0` if key does not exist). |
| **TTL** | `key` | O(1) | Returns the remaining time to live of a key in seconds. | Integer (seconds, `-1` if no expiry, `-2` if key doesn't exist). |

---

## Strings (and Integers)

| Command | Arguments | Complexity | Description | Return Value |
|---------|-----------|------------|-------------|--------------|
| **SET** | `key value` | O(1) | Set `key` to hold the string `value`. | Simple string `OK`. |
| **GET** | `key` | O(1) | Get the value of `key`. | Bulk string (value) or `nil`. |
| **INCR**| `key` | O(1) | Increments the number stored at `key` by one. | Integer (the value after increment). |
| **DECR**| `key` | O(1) | Decrements the number stored at `key` by one. | Integer (the value after decrement). |

---

## Lists

Lists in Radish are implemented using a Linked List.

| Command | Arguments | Complexity | Description | Return Value |
|---------|-----------|------------|-------------|--------------|
| **LPUSH**| `key value [v...]` | O(1) | Prepends one or more values to a list. | Integer (length of the list after push). |
| **LPOP** | `key` | O(1) | Removes and returns the first element of the list. | Bulk string (the element) or `nil`. |
| **LRANGE**| `key start stop` | O(S) | Returns the specified elements of the list. | Array of elements in the specified range. |

---

## Hashes

Hashes are string-to-string maps.

| Command | Arguments | Complexity | Description | Return Value |
|---------|-----------|------------|-------------|--------------|
| **HSET** | `key field value`| O(1) | Sets field in the hash stored at key to value. | Integer (`1` if new field, `0` if updated). |
| **HGET** | `key field` | O(1) | Returns the value associated with field in the hash. | Bulk string (value) or `nil`. |

---

## Sets

Sets are unordered collections of unique strings.

| Command | Arguments | Complexity | Description | Return Value |
|---------|-----------|------------|-------------|--------------|
| **SADD** | `key member [m...]`| O(N) | Add one or more members to a set. | Integer (number of members added). |
| **SREM** | `key member [m...]`| O(N) | Remove one or more members from a set. | Integer (number of members removed). |
| **SMEMBERS**| `key` | O(N) | Get all the members in a set. | Array of all members. |

---

## Sorted Sets

Sorted sets are ordered collections of unique strings, ordered by a floating-point score.

| Command | Arguments | Complexity | Description | Return Value |
|---------|-----------|------------|-------------|--------------|
| **ZADD** | `key score member` | O(log(N)) | Add one member to a sorted set, or update its score if it already exists. | Integer (`1` if new, `0` if updated). |
| **ZREM** | `key member` | O(log(N)) | Remove one member from a sorted set. | Integer (`1` if removed, `0` if it didn't exist). |
| **ZRANGE**| `key start stop` | O(log(N)+M)| Return a range of members in a sorted set, by index. | Array of members. |

---

## Transactions

Radish supports standard transaction blocks. When in a transaction block, commands are queued instead of executed.

| Command | Arguments | Complexity | Description | Return Value |
|---------|-----------|------------|-------------|--------------|
| **MULTI**| *(none)* | O(1) | Marks the start of a transaction block. | Simple string `OK`. |
| **EXEC** | *(none)* | O(N) | Executes all previously queued commands in a transaction and restores connection state. | Array containing the return values of all commands. |
| **DISCARD**| *(none)*| O(1) | Flushes all previously queued commands and restores connection state. | Simple string `OK`. |

---

## Pub/Sub

Pub/Sub allows clients to subscribe to channels and receive messages published to those channels.

| Command | Arguments | Complexity | Description | Return Value |
|---------|-----------|------------|-------------|--------------|
| **PUBLISH**| `channel msg` | O(N) | Posts a message to the given channel. | Integer (number of clients that received the message). |
| **SUBSCRIBE**| `channel [c...]` | O(N) | Subscribes the client to the specified channels. | Array (acknowledging subscription for each channel). |
| **UNSUBSCRIBE**| `channel [c...]` | O(N) | Unsubscribes the client from the given channels. | Array (acknowledging unsubscription). |

---

## Radish Custom CLI Specific Commands

These commands are strictly for the Radish Custom Java CLI client (`java -cp out com.radish.Main cli`) and are processed client-side.

| Command | Description |
|---------|-------------|
| **history** | View the list of all commands previously executed in this session. |
| **!N** | Execute the Nth command from the history (e.g., `!3`). |
| **watch X CMD** | Continuously clear the screen and run `CMD` every `X` seconds (e.g. `watch 2 KEYS *`). Press Ctrl+C to exit. |
| **clear** | Clears the terminal screen. |
| **help** | Shows available client-side commands. |
| **quit** / **exit** | Closes the CLI client. |
