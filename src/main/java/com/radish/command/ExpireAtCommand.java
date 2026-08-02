package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the EXPIREAT command.
 * EXPIREAT key timestamp
 */
public class ExpireAtCommand implements CommandHandler {

    private final StorageEngine storage;

    public ExpireAtCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 2) {
            return RespError.wrongNumberOfArguments("EXPIREAT");
        }

        String key = args.get(0);
        long timestamp;
        try {
            timestamp = Long.parseLong(args.get(1));
        } catch (NumberFormatException e) {
            return RespError.err("value is not an integer or out of range");
        }

        boolean set = storage.expireAt(key, timestamp);
        return set ? 1 : 0;
    }
}
