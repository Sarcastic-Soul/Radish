package com.radish.command;

import com.radish.persistence.AofWriter;
import com.radish.protocol.RespCommand;
import com.radish.protocol.RespError;
import com.radish.pubsub.PubSubManager;
import com.radish.storage.StorageEngine;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Routes parsed commands to the correct {@link CommandHandler}.
 *
 * <p>Also handles AOF write-through — every mutating command is appended to the AOF
 * after successful dispatch.
 */
public class CommandDispatcher {

    private final Map<String, CommandHandler> handlers = new HashMap<>();

    /** Commands that mutate state and must be written to AOF. */
    private static final Set<String> WRITE_COMMANDS = Set.of(
        "SET", "DEL", "INCR", "DECR",
        "LPUSH", "LPOP",
        "HSET",
        "SADD", "SREM",
        "ZADD", "ZREM",
        "EXPIRE", "FLUSHALL"
    );

    private AofWriter aofWriter; // nullable — null means AOF disabled

    public CommandDispatcher(StorageEngine storage) {
        this(storage, new PubSubManager(), null);
    }

    public CommandDispatcher(StorageEngine storage, PubSubManager pubSub, AofWriter aofWriter) {
        this.aofWriter = aofWriter;

        // Phase 1 — Core
        handlers.put("PING",       new PingCommand());
        handlers.put("SET",        new SetCommand(storage));
        handlers.put("GET",        new GetCommand(storage));
        handlers.put("DEL",        new DelCommand(storage));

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

        // Phase 3 — Core utility commands
        handlers.put("EXISTS",     new ExistsCommand(storage));
        handlers.put("TYPE",       new TypeCommand(storage));
        handlers.put("KEYS",       new KeysCommand(storage));
        handlers.put("FLUSHALL",   new FlushAllCommand(storage));
        handlers.put("DBSIZE",     new DbSizeCommand(storage));
        handlers.put("INFO",       new InfoCommand(storage));
        handlers.put("BGREWRITEAOF", new BgRewriteAofCommand((com.radish.storage.InMemoryStorage) storage, aofWriter, "radish.aof"));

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

    /**
     * Dispatches the command to the appropriate handler.
     * If AOF is enabled and the command is a write command, appends it to the AOF.
     */
    public Object dispatch(RespCommand command) {
        CommandHandler handler = handlers.get(command.getCommand());

        if (handler == null) {
            return RespError.err("unknown command '" + command.getCommand() + "'");
        }

        Object result = handler.execute(command.getArguments());

        // AOF write-through for mutating commands (only if not an error result)
        if (aofWriter != null && WRITE_COMMANDS.contains(command.getCommand())
                && !(result instanceof RespError)) {
            aofWriter.write(command.getCommand(), command.getArguments());
        }

        return result;
    }

    public void setAofWriter(AofWriter writer) {
        this.aofWriter = writer;
    }
}
