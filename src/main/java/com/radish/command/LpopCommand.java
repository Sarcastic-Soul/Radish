package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the LPOP command.
 *
 * LPOP key  → element (bulk string) or nil
 */
public class LpopCommand implements CommandHandler {

    private final StorageEngine storage;

    public LpopCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 1) {
            return RespError.wrongNumberOfArguments("LPOP");
        }

        try {
            return storage.lpop(args.get(0));
        } catch (ClassCastException e) {
            return new RespError(e.getMessage());
        }
    }
}
