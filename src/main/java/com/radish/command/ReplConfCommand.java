package com.radish.command;

import com.radish.protocol.RespSimpleString;

import java.util.List;

/**
 * Handles REPLCONF command.
 * REPLCONF listening-port <port> | REPLCONF ACK <offset>
 */
public class ReplConfCommand implements CommandHandler {

    @Override
    public Object execute(List<String> args) {
        return RespSimpleString.OK;
    }
}
