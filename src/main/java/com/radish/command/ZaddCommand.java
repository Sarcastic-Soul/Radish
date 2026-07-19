package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * ZADD key score member  → (integer) 1 if new, 0 if score updated
 */
public class ZaddCommand implements CommandHandler {
    private final StorageEngine storage;
    public ZaddCommand(StorageEngine storage) { this.storage = storage; }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 3) return RespError.wrongNumberOfArguments("ZADD");
        String key = args.get(0);
        double score;
        try {
            score = Double.parseDouble(args.get(1));
        } catch (NumberFormatException e) {
            return RespError.err("value is not a valid float");
        }
        String member = args.get(2);
        try {
            return storage.zadd(key, score, member);
        } catch (ClassCastException e) {
            return new RespError(e.getMessage());
        }
    }
}
