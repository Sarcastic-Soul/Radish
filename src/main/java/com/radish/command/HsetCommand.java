package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the HSET command.
 *
 * HSET key field value  → (integer) 1 if new field, 0 if updated
 */
public class HsetCommand implements CommandHandler {

    private final StorageEngine storage;

    public HsetCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 3) {
            return RespError.wrongNumberOfArguments("HSET");
        }

        String key = args.get(0);
        String field = args.get(1);
        String value = args.get(2);

        try {
            int result = storage.hset(key, field, value);
            return result;
        } catch (ClassCastException e) {
            return new RespError(e.getMessage());
        }
    }
}
