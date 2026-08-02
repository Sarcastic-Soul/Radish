package com.radish.command;

import com.radish.protocol.RespMap;
import com.radish.protocol.RespError;
import com.radish.replication.ReplicationManager;
import com.radish.server.NioSession;

import java.util.Collections;
import java.util.List;

/**
 * Handles the HELLO command for RESP2/RESP3 protocol negotiation.
 * HELLO [protover]
 */
public class HelloCommand implements CommandHandler {

    private final ReplicationManager replicationManager;
    private NioSession activeSession;

    public HelloCommand(ReplicationManager replicationManager) {
        this.replicationManager = replicationManager;
    }

    public void setActiveSession(NioSession session) {
        this.activeSession = session;
    }

    @Override
    public Object execute(List<String> args) {
        int version = 2;
        if (!args.isEmpty()) {
            try {
                version = Integer.parseInt(args.get(0));
            } catch (NumberFormatException e) {
                return RespError.err("NOPROTO unsupported protocol version");
            }
        }

        if (version != 2 && version != 3) {
            return RespError.err("NOPROTO unsupported protocol version");
        }

        if (activeSession != null) {
            activeSession.setProtocolVersion(version);
        }

        RespMap map = new RespMap();
        map.put("server", "radish");
        map.put("version", "3.0.0");
        map.put("proto", (long) version);
        map.put("id", 1L);
        map.put("mode", "standalone");
        map.put("role", (replicationManager != null && !replicationManager.isMaster()) ? "slave" : "master");
        map.put("modules", Collections.emptyList());

        return map;
    }
}
