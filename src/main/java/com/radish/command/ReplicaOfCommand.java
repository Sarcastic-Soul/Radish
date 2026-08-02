package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.protocol.RespSimpleString;
import com.radish.replication.ReplicationManager;
import com.radish.storage.InMemoryStorage;

import java.util.List;

/**
 * Handles REPLICAOF and SLAVEOF commands.
 * REPLICAOF host port  | REPLICAOF NO ONE
 */
public class ReplicaOfCommand implements CommandHandler {

    private final ReplicationManager replicationManager;
    private final InMemoryStorage storage;
    private final CommandDispatcher dispatcher;
    private final int serverPort;

    public ReplicaOfCommand(ReplicationManager replicationManager, InMemoryStorage storage, CommandDispatcher dispatcher, int serverPort) {
        this.replicationManager = replicationManager;
        this.storage = storage;
        this.dispatcher = dispatcher;
        this.serverPort = serverPort;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() < 2) {
            return RespError.wrongNumberOfArguments("REPLICAOF");
        }

        String host = args.get(0);
        String portStr = args.get(1);

        if (host.equalsIgnoreCase("NO") && portStr.equalsIgnoreCase("ONE")) {
            replicationManager.detachFromMaster();
            return RespSimpleString.OK;
        }

        try {
            int port = Integer.parseInt(portStr);
            replicationManager.connectToMaster(host, port, serverPort, storage, dispatcher);
            return RespSimpleString.OK;
        } catch (NumberFormatException e) {
            return RespError.err("value is not an integer or out of range");
        }
    }
}
