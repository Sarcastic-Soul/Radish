package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * SMEMBERS key  → array of all members in the set
 */
public class SmembersCommand implements CommandHandler {
    private final StorageEngine storage;
    public SmembersCommand(StorageEngine storage) { this.storage = storage; }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 1) return RespError.wrongNumberOfArguments("SMEMBERS");
        try {
            Set<String> members = storage.smembers(args.get(0));
            return new ArrayList<>(members);
        } catch (ClassCastException e) {
            return new RespError(e.getMessage());
        }
    }
}
