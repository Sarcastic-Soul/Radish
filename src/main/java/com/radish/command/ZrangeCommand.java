package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * ZRANGE key start stop  → array of members ordered by score ascending
 */
public class ZrangeCommand implements CommandHandler {
    private final StorageEngine storage;
    public ZrangeCommand(StorageEngine storage) { this.storage = storage; }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 3) return RespError.wrongNumberOfArguments("ZRANGE");
        String key = args.get(0);
        int start, stop;
        try {
            start = Integer.parseInt(args.get(1));
            stop  = Integer.parseInt(args.get(2));
        } catch (NumberFormatException e) {
            return RespError.err("value is not an integer or out of range");
        }
        try {
            return storage.zrange(key, start, stop);
        } catch (ClassCastException e) {
            return new RespError(e.getMessage());
        }
    }
}
