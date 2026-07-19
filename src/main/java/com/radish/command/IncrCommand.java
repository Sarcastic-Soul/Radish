package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the INCR command.
 *
 * INCR key  → (integer) value after increment
 *
 * If key does not exist, it is set to 0 before the operation.
 */
public class IncrCommand implements CommandHandler {

    private final StorageEngine storage;

    public IncrCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 1) {
            return RespError.wrongNumberOfArguments("INCR");
        }

        try {
            long value = storage.incr(args.get(0));
            return (int) value;
        } catch (NumberFormatException e) {
            return RespError.err("value is not an integer or out of range");
        }
    }
}
