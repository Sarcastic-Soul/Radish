package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the GETSET command.
 * GETSET key value
 */
public class GetsetCommand implements CommandHandler {

    private final StorageEngine storage;

    public GetsetCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 2) {
            return RespError.wrongNumberOfArguments("GETSET");
        }

        return storage.getset(args.get(0), args.get(1));
    }
}
