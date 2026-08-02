package com.radish.command;

import com.radish.persistence.RdbWriter;
import com.radish.protocol.RespSimpleString;
import com.radish.storage.InMemoryStorage;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the BGSAVE command.
 * Asynchronously saves the database dataset to disk in a background thread.
 */
public class BgsaveCommand implements CommandHandler {

    private final StorageEngine storage;
    private final String rdbFilePath;

    public BgsaveCommand(StorageEngine storage, String rdbFilePath) {
        this.storage = storage;
        this.rdbFilePath = rdbFilePath;
    }

    @Override
    public Object execute(List<String> args) {
        if (storage instanceof InMemoryStorage ims) {
            RdbWriter.bgSave(rdbFilePath, ims);
            return new RespSimpleString("Background saving started");
        }
        return com.radish.protocol.RespError.err("ERR storage engine does not support RDB snapshotting");
    }
}
