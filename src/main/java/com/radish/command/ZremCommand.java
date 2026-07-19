package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * ZREM key member  → (integer) 1 if removed, 0 if not found
 */
public class ZremCommand implements CommandHandler {
    private final StorageEngine storage;
    public ZremCommand(StorageEngine storage) { this.storage = storage; }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 2) return RespError.wrongNumberOfArguments("ZREM");
        try {
            return storage.zrem(args.get(0), args.get(1));
        } catch (ClassCastException e) {
            return new RespError(e.getMessage());
        }
    }
}
