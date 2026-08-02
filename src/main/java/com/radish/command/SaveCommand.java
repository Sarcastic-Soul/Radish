package com.radish.command;

import com.radish.persistence.RdbWriter;
import com.radish.protocol.RespSimpleString;
import com.radish.storage.InMemoryStorage;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the SAVE command.
 * Synchronously saves the database dataset to disk.
 */
public class SaveCommand implements CommandHandler {

    private final StorageEngine storage;
    private final String rdbFilePath;

    public SaveCommand(StorageEngine storage, String rdbFilePath) {
        this.storage = storage;
        this.rdbFilePath = rdbFilePath;
    }

    @Override
    public Object execute(List<String> args) {
        if (storage instanceof InMemoryStorage ims) {
            boolean success = RdbWriter.save(rdbFilePath, ims);
            if (success) {
                return RespSimpleString.OK;
            } else {
                return com.radish.protocol.RespError.err("ERR failed to save RDB snapshot");
            }
        }
        return com.radish.protocol.RespError.err("ERR storage engine does not support RDB snapshotting");
    }
}
