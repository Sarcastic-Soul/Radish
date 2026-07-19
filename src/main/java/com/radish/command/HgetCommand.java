package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the HGET command.
 *
 * HGET key field  → value (bulk string) or nil
 */
public class HgetCommand implements CommandHandler {

    private final StorageEngine storage;

    public HgetCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 2) {
            return RespError.wrongNumberOfArguments("HGET");
        }

        try {
            return storage.hget(args.get(0), args.get(1));
        } catch (ClassCastException e) {
            return new RespError(e.getMessage());
        }
    }
}
