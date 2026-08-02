package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the PERSIST command.
 * PERSIST key
 */
public class PersistCommand implements CommandHandler {

    private final StorageEngine storage;

    public PersistCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 1) {
            return RespError.wrongNumberOfArguments("PERSIST");
        }

        boolean removed = storage.persist(args.get(0));
        return removed ? 1 : 0;
    }
}
