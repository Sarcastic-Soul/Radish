package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the GET command.
 *
 * GET key → value (bulk string) or nil (null bulk string)
 */
public class GetCommand implements CommandHandler {

    private final StorageEngine storage;

    public GetCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 1) {
            return RespError.wrongNumberOfArguments("GET");
        }

        String key = args.get(0);

        // Returns null if key doesn't exist → encoder writes $-1\r\n (nil)
        return storage.get(key);
    }
}
