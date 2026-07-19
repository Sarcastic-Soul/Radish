package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * SADD key member [member ...]  → (integer) number of new members added
 */
public class SaddCommand implements CommandHandler {
    private final StorageEngine storage;
    public SaddCommand(StorageEngine storage) { this.storage = storage; }

    @Override
    public Object execute(List<String> args) {
        if (args.size() < 2) return RespError.wrongNumberOfArguments("SADD");
        String key = args.get(0);
        List<String> members = args.subList(1, args.size());
        try {
            return storage.sadd(key, members);
        } catch (ClassCastException e) {
            return new RespError(e.getMessage());
        }
    }
}
