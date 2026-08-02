package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the PEXPIREAT command.
 * PEXPIREAT key milliseconds-timestamp
 */
public class PexpireAtCommand implements CommandHandler {

    private final StorageEngine storage;

    public PexpireAtCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 2) {
            return RespError.wrongNumberOfArguments("PEXPIREAT");
        }

        String key = args.get(0);
        long timestamp;
        try {
            timestamp = Long.parseLong(args.get(1));
        } catch (NumberFormatException e) {
            return RespError.err("value is not an integer or out of range");
        }

        boolean set = storage.pexpireAt(key, timestamp);
        return set ? 1 : 0;
    }
}
