package com.radish.command;

import com.radish.storage.StorageEngine;

import java.util.List;
import java.util.Map;

/**
 * INFO  → bulk string with server statistics
 */
public class InfoCommand implements CommandHandler {
    private final StorageEngine storage;
    public InfoCommand(StorageEngine storage) { this.storage = storage; }

    @Override
    public Object execute(List<String> args) {
        Map<String, String> infoMap = storage.info();
        StringBuilder sb = new StringBuilder();
        sb.append("# Radish Server\r\n");
        for (Map.Entry<String, String> entry : infoMap.entrySet()) {
            sb.append(entry.getKey()).append(":").append(entry.getValue()).append("\r\n");
        }
        return sb.toString();
    }
}
