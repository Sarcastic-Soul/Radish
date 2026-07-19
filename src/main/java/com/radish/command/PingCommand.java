package com.radish.command;

import com.radish.protocol.RespSimpleString;

import java.util.List;

/**
 * Handles the PING command.
 *
 * PING        → PONG
 * PING hello  → hello
 */
public class PingCommand implements CommandHandler {

    @Override
    public Object execute(List<String> args) {
        if (args.isEmpty()) {
            return RespSimpleString.PONG;
        }
        return args.get(0);
    }
}
