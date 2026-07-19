package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the DEL command.
 *
 * DEL key [key ...]  → (integer) number of keys deleted
 */
public class DelCommand implements CommandHandler {

    private final StorageEngine storage;

    public DelCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.isEmpty()) {
            return RespError.wrongNumberOfArguments("DEL");
        }

        int deleted = 0;
        for (String key : args) {
            if (storage.delete(key)) {
                deleted++;
            }
        }

        return deleted;
    }
}
