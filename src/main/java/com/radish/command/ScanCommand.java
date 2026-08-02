package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.storage.ScanResult;
import com.radish.storage.StorageEngine;

import java.util.List;

/**
 * Handles the SCAN command.
 * SCAN cursor [MATCH pattern] [COUNT count]
 */
public class ScanCommand implements CommandHandler {

    private final StorageEngine storage;

    public ScanCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.isEmpty()) {
            return RespError.wrongNumberOfArguments("SCAN");
        }

        long cursor;
        try {
            cursor = Long.parseLong(args.get(0));
        } catch (NumberFormatException e) {
            return RespError.err("value is not an integer or out of range");
        }

        String matchPattern = "*";
        int count = 10;

        for (int i = 1; i < args.size(); i++) {
            String arg = args.get(i);
            if (arg.equalsIgnoreCase("MATCH") && i + 1 < args.size()) {
                matchPattern = args.get(++i);
            } else if (arg.equalsIgnoreCase("COUNT") && i + 1 < args.size()) {
                try {
                    count = Integer.parseInt(args.get(++i));
                } catch (NumberFormatException e) {
                    return RespError.err("value is not an integer or out of range");
                }
            }
        }

        ScanResult result = storage.scan(cursor, matchPattern, count);
        return List.of(String.valueOf(result.getNextCursor()), result.getKeys());
    }
}
