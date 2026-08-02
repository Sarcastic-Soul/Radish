package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.protocol.RespSimpleString;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the PSETEX command.
 * PSETEX key milliseconds value
 */
public class PsetexCommand implements CommandHandler {

    private final StorageEngine storage;

    public PsetexCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 3) {
            return RespError.wrongNumberOfArguments("PSETEX");
        }

        String key = args.get(0);
        long millis;
        try {
            millis = Long.parseLong(args.get(1));
        } catch (NumberFormatException e) {
            return RespError.err("value is not an integer or out of range");
        }
        String value = args.get(2);

        storage.psetex(key, millis, value);
        return RespSimpleString.OK;
    }
}
