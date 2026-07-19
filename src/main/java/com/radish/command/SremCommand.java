package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * SREM key member [member ...]  → (integer) number of members removed
 */
public class SremCommand implements CommandHandler {
    private final StorageEngine storage;
    public SremCommand(StorageEngine storage) { this.storage = storage; }

    @Override
    public Object execute(List<String> args) {
        if (args.size() < 2) return RespError.wrongNumberOfArguments("SREM");
        String key = args.get(0);
        List<String> members = args.subList(1, args.size());
        try {
            return storage.srem(key, members);
        } catch (ClassCastException e) {
            return new RespError(e.getMessage());
        }
    }
}
