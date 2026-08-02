package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the PTTL command.
 * PTTL key
 */
public class PttlCommand implements CommandHandler {

    private final StorageEngine storage;

    public PttlCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 1) {
            return RespError.wrongNumberOfArguments("PTTL");
        }

        return storage.pttl(args.get(0));
    }
}
