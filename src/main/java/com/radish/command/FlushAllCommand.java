package com.radish.command;

import com.radish.protocol.RespSimpleString;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * FLUSHALL  → OK  (removes all keys)
 */
public class FlushAllCommand implements CommandHandler {
    private final StorageEngine storage;
    public FlushAllCommand(StorageEngine storage) { this.storage = storage; }

    @Override
    public Object execute(List<String> args) {
        storage.flushAll();
        return RespSimpleString.OK;
    }
}
