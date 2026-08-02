package com.radish.protocol;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Represents a RESP3 Map data structure (%N\r\n...).
 */
public class RespMap {

    private final Map<Object, Object> entries;

    public RespMap() {
        this.entries = new LinkedHashMap<>();
    }

    public RespMap(Map<?, ?> map) {
        this.entries = new LinkedHashMap<>(map);
    }

    public void put(Object key, Object value) {
        entries.put(key, value);
    }

    public Map<Object, Object> getEntries() {
        return entries;
    }

    public int size() {
        return entries.size();
    }
}
