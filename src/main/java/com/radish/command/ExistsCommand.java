package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * EXISTS key [key ...]  → (integer) number of keys that exist
 */
public class ExistsCommand implements CommandHandler {
    private final StorageEngine storage;
    public ExistsCommand(StorageEngine storage) { this.storage = storage; }

    @Override
    public Object execute(List<String> args) {
        if (args.isEmpty()) return RespError.wrongNumberOfArguments("EXISTS");
        int count = 0;
        for (String key : args) if (storage.exists(key)) count++;
        return count;
    }
}
