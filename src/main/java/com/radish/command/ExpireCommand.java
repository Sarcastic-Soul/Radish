package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the EXPIRE command.
 *
 * EXPIRE key seconds  → (integer) 1 if timeout set, 0 if key doesn't exist
 */
public class ExpireCommand implements CommandHandler {

    private final StorageEngine storage;

    public ExpireCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 2) {
            return RespError.wrongNumberOfArguments("EXPIRE");
        }

        String key = args.get(0);

        long seconds;
        try {
            seconds = Long.parseLong(args.get(1));
        } catch (NumberFormatException e) {
            return RespError.err("value is not an integer or out of range");
        }

        boolean set = storage.expire(key, seconds);
        return set ? 1 : 0;
    }
}
