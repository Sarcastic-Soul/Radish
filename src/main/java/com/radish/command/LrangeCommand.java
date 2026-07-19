package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the LRANGE command.
 *
 * LRANGE key start stop  → array of elements
 */
public class LrangeCommand implements CommandHandler {

    private final StorageEngine storage;

    public LrangeCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 3) {
            return RespError.wrongNumberOfArguments("LRANGE");
        }

        String key = args.get(0);

        int start;
        int stop;
        try {
            start = Integer.parseInt(args.get(1));
            stop = Integer.parseInt(args.get(2));
        } catch (NumberFormatException e) {
            return RespError.err("value is not an integer or out of range");
        }

        try {
            return storage.lrange(key, start, stop);
        } catch (ClassCastException e) {
            return new RespError(e.getMessage());
        }
    }
}
