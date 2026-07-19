package com.radish.command;

import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * DBSIZE  → (integer) number of keys in the store
 */
public class DbSizeCommand implements CommandHandler {
    private final StorageEngine storage;
    public DbSizeCommand(StorageEngine storage) { this.storage = storage; }

    @Override
    public Object execute(List<String> args) {
        return storage.dbSize();
    }
}
