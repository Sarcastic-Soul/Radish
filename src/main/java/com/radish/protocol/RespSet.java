package com.radish.protocol;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Represents a RESP3 Set data structure (~N\r\n...).
 */
public class RespSet {

    private final Set<Object> members;

    public RespSet() {
        this.members = new LinkedHashSet<>();
    }

    public RespSet(Set<?> set) {
        this.members = new LinkedHashSet<>(set);
    }

    public void add(Object member) {
        members.add(member);
    }

    public Set<Object> getMembers() {
        return members;
    }

    public int size() {
        return members.size();
    }
}
