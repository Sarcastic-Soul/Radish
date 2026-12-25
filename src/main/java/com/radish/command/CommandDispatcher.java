package com.radish.command;

import com.radish.persistence.AofWriter;
import com.radish.protocol.RespCommand;
import com.radish.protocol.RespError;
import com.radish.pubsub.PubSubManager;
import com.radish.replication.ReplicationManager;
import com.radish.storage.InMemoryStorage;
import com.radish.storage.StorageEngine;
import com.radish.transaction.WatchManager;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Routes parsed commands to the correct {@link CommandHandler}.
 *
 * <p>Also handles AOF write-through and Replication broadcasting for mutating commands.
 */
public class CommandDispatcher {

    private final Map<String, CommandHandler> handlers = new HashMap<>();
    private final WatchManager watchManager;
    private final ReplicationManager replicationManager;

    /** Commands that mutate state and must be written to AOF & replicated. */
    private static final Set<String> WRITE_COMMANDS = Set.of(
        "SET", "DEL", "INCR", "DECR",
        "LPUSH", "LPOP",
        "HSET",
        "SADD", "SREM",
        "ZADD", "ZREM",
        "EXPIRE", "EXPIREAT", "PEXPIRE", "PEXPIREAT", "PERSIST",
        "SETNX", "SETEX", "PSETEX", "GETSET",
        "FLUSHALL"
    );

    private AofWriter aofWriter; // nullable — null means AOF disabled

    public CommandDispatcher(StorageEngine storage) {
        this(storage, new PubSubManager(), null, "dump.rdb", new ReplicationManager(), 6379);
    }

    public CommandDispatcher(StorageEngine storage, PubSubManager pubSub, AofWriter aofWriter) {
        this(storage, pubSub, aofWriter, "dump.rdb", new ReplicationManager(), 6379);
    }

    public CommandDispatcher(StorageEngine storage, PubSubManager pubSub, AofWriter aofWriter, String rdbFilePath) {
        this(storage, pubSub, aofWriter, rdbFilePath, new ReplicationManager(), 6379);
    }

    public CommandDispatcher(StorageEngine storage, PubSubManager pubSub, AofWriter aofWriter, String rdbFilePath, ReplicationManager replicationManager, int serverPort) {
        this.aofWriter = aofWriter;
        this.watchManager = new WatchManager();
        this.replicationManager = (replicationManager != null) ? replicationManager : new ReplicationManager();

        if (storage instanceof InMemoryStorage ims) {
            ims.setWatchManager(watchManager);
        }

        registerHandlers(storage, pubSub, rdbFilePath, serverPort);
    }

    private void registerHandlers(StorageEngine storage, PubSubManager pubSub, String rdbFilePath, int serverPort) {
        // Phase 1 — Core
        handlers.put("PING",       new PingCommand());
        handlers.put("HELLO",      new HelloCommand(this.replicationManager));
        handlers.put("SET",        new SetCommand(storage));
        handlers.put("GET",        new GetCommand(storage));
        handlers.put("DEL",        new DelCommand(storage));

        // RDB persistence
        handlers.put("SAVE",       new SaveCommand(storage, rdbFilePath));
        handlers.put("BGSAVE",     new BgsaveCommand(storage, rdbFilePath));

        // Replication
        if (storage instanceof InMemoryStorage ims) {
            handlers.put("REPLICAOF",  new ReplicaOfCommand(this.replicationManager, ims, this, serverPort));
            handlers.put("SLAVEOF",    new ReplicaOfCommand(this.replicationManager, ims, this, serverPort));
        }
        handlers.put("PSYNC",      new PsyncCommand(this.replicationManager, storage, rdbFilePath));
        handlers.put("SYNC",       new PsyncCommand(this.replicationManager, storage, rdbFilePath));
        handlers.put("REPLCONF",   new ReplConfCommand());

        // Phase 2 — Data types
        handlers.put("LPUSH",      new LpushCommand(storage));
        handlers.put("LPOP",       new LpopCommand(storage));
        handlers.put("LRANGE",     new LrangeCommand(storage));
        handlers.put("INCR",       new IncrCommand(storage));
        handlers.put("DECR",       new DecrCommand(storage));
        handlers.put("HSET",       new HsetCommand(storage));
        handlers.put("HGET",       new HgetCommand(storage));
        handlers.put("EXPIRE",     new ExpireCommand(storage));
        handlers.put("TTL",        new TtlCommand(storage));

        // Extended Expiry
        handlers.put("EXPIREAT",   new ExpireAtCommand(storage));
        handlers.put("PEXPIRE",    new PexpireCommand(storage));
        handlers.put("PEXPIREAT",  new PexpireAtCommand(storage));
        handlers.put("PERSIST",    new PersistCommand(storage));
        handlers.put("PTTL",       new PttlCommand(storage));

        // Extended Strings
        handlers.put("SETNX",      new SetnxCommand(storage));
        handlers.put("SETEX",      new SetexCommand(storage));
        handlers.put("PSETEX",     new PsetexCommand(storage));
        handlers.put("GETSET",     new GetsetCommand(storage));

        // Phase 3 — Core utility commands
        handlers.put("EXISTS",     new ExistsCommand(storage));
        handlers.put("TYPE",       new TypeCommand(storage));
        handlers.put("KEYS",       new KeysCommand(storage));
        handlers.put("SCAN",       new ScanCommand(storage));
        handlers.put("FLUSHALL",   new FlushAllCommand(storage));
        handlers.put("DBSIZE",     new DbSizeCommand(storage));
        handlers.put("INFO",       new InfoCommand(storage));
        if (storage instanceof InMemoryStorage ims) {
            handlers.put("BGREWRITEAOF", new BgRewriteAofCommand(ims, aofWriter, "radish.aof"));
        }

        // Phase 3 — Sets
        handlers.put("SADD",       new SaddCommand(storage));
        handlers.put("SREM",       new SremCommand(storage));
        handlers.put("SMEMBERS",   new SmembersCommand(storage));

        // Phase 3 — Sorted Sets
        handlers.put("ZADD",       new ZaddCommand(storage));
        handlers.put("ZRANGE",     new ZrangeCommand(storage));
        handlers.put("ZREM",       new ZremCommand(storage));

        // Phase 3 — Pub/Sub
        handlers.put("PUBLISH",    new PublishCommand(pubSub));
        handlers.put("SUBSCRIBE",  new SubscribeCommand(pubSub));
        handlers.put("UNSUBSCRIBE",new UnsubscribeCommand(pubSub));
    }

    public WatchManager getWatchManager() {
        return watchManager;
    }

    public ReplicationManager getReplicationManager() {
        return replicationManager;
    }

    /**
     * Dispatches the command to the appropriate handler.
     * Appends to AOF and broadcasts to replicas if mutating.
     */
    public Object dispatch(RespCommand command) {
        CommandHandler handler = handlers.get(command.getCommand());

        if (handler == null) {
            return RespError.err("unknown command '" + command.getCommand() + "'");
        }

        Object result = handler.execute(command.getArguments());

        boolean isSet = command.getCommand().equals("SET");
        boolean conditionFailed = isSet && result == null; // SET NX/XX changed nothing

        if (!(result instanceof RespError) && !conditionFailed && WRITE_COMMANDS.contains(command.getCommand())) {
            RespCommand record = isSet ? SetCommand.withoutCondition(command) : command;
            // AOF write-through
            if (aofWriter != null) {
                aofWriter.write(record.getCommand(), record.getArguments());
            }
            // Replication streaming
            replicationManager.broadcast(record);
        }

        return result;
    }

    public CommandHandler getHandler(String name) {
        return handlers.get(name);
    }

    public void setAofWriter(AofWriter writer) {
        this.aofWriter = writer;
    }
}
