package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.protocol.RespSimpleString;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the SETEX command.
 * SETEX key seconds value
 */
public class SetexCommand implements CommandHandler {

    private final StorageEngine storage;

    public SetexCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 3) {
            return RespError.wrongNumberOfArguments("SETEX");
        }

        String key = args.get(0);
        long seconds;
        try {
            seconds = Long.parseLong(args.get(1));
        } catch (NumberFormatException e) {
            return RespError.err("value is not an integer or out of range");
        }
        String value = args.get(2);

        storage.setex(key, seconds, value);
        return RespSimpleString.OK;
    }
}
