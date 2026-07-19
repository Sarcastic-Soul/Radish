package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * KEYS pattern  → array of matching key names
 */
public class KeysCommand implements CommandHandler {
    private final StorageEngine storage;
    public KeysCommand(StorageEngine storage) { this.storage = storage; }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 1) return RespError.wrongNumberOfArguments("KEYS");
        Set<String> matching = storage.keys(args.get(0));
        return new ArrayList<>(matching);
    }
}
