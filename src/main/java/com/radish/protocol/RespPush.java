package com.radish.protocol;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents a RESP3 Push out-of-band notification (>N\r\n...).
 */
public class RespPush {

    private final List<Object> elements;

    public RespPush() {
        this.elements = new ArrayList<>();
    }

    public RespPush(List<?> elements) {
        this.elements = new ArrayList<>(elements);
    }

    public void add(Object element) {
        elements.add(element);
    }

    public List<Object> getElements() {
        return elements;
    }

    public int size() {
        return elements.size();
    }
}
