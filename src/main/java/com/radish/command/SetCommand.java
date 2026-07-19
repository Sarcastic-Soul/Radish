package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.protocol.RespSimpleString;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the SET command.
 *
 * SET key value → OK
 */
public class SetCommand implements CommandHandler {

    private final StorageEngine storage;

    public SetCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() < 2) {
            return RespError.wrongNumberOfArguments("SET");
        }

        String key = args.get(0);
        String value = args.get(1);

        storage.set(key, value);

        return RespSimpleString.OK;
    }
}
