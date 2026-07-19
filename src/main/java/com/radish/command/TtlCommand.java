package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the TTL command.
 *
 * TTL key  → (integer) seconds remaining, -1 if no expiry, -2 if key missing
 */
public class TtlCommand implements CommandHandler {

    private final StorageEngine storage;

    public TtlCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 1) {
            return RespError.wrongNumberOfArguments("TTL");
        }

        long ttl = storage.ttl(args.get(0));
        return (int) ttl;
    }
}
