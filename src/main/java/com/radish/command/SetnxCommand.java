package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the SETNX command.
 * SETNX key value
 */
public class SetnxCommand implements CommandHandler {

    private final StorageEngine storage;

    public SetnxCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 2) {
            return RespError.wrongNumberOfArguments("SETNX");
        }

        boolean set = storage.setnx(args.get(0), args.get(1));
        return set ? 1 : 0;
    }
}
