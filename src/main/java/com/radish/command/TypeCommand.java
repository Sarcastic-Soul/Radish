package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.protocol.RespSimpleString;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * TYPE key  → simple string: string | list | hash | set | zset | none
 */
public class TypeCommand implements CommandHandler {
    private final StorageEngine storage;
    public TypeCommand(StorageEngine storage) { this.storage = storage; }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 1) return RespError.wrongNumberOfArguments("TYPE");
        return new RespSimpleString(storage.type(args.get(0)));
    }
}
