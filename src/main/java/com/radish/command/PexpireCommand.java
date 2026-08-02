package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the PEXPIRE command.
 * PEXPIRE key milliseconds
 */
public class PexpireCommand implements CommandHandler {

    private final StorageEngine storage;

    public PexpireCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 2) {
            return RespError.wrongNumberOfArguments("PEXPIRE");
        }

        String key = args.get(0);
        long millis;
        try {
            millis = Long.parseLong(args.get(1));
        } catch (NumberFormatException e) {
            return RespError.err("value is not an integer or out of range");
        }

        boolean set = storage.pexpire(key, millis);
        return set ? 1 : 0;
    }
}
