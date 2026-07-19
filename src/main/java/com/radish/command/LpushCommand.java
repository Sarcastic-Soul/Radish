package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the LPUSH command.
 *
 * LPUSH key value [value ...]  → (integer) length of list after push
 */
public class LpushCommand implements CommandHandler {

    private final StorageEngine storage;

    public LpushCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() < 2) {
            return RespError.wrongNumberOfArguments("LPUSH");
        }

        String key = args.get(0);
        List<String> values = args.subList(1, args.size());

        try {
            long length = storage.lpush(key, values);
            return (int) length;
        } catch (ClassCastException e) {
            return new RespError(e.getMessage());
        }
    }
}
