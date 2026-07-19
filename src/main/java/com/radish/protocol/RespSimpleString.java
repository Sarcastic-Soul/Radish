package com.radish.protocol;

/**
 * Wrapper that tells the encoder to emit a RESP Simple String ({@code +OK\r\n})
 * instead of a Bulk String ({@code $2\r\nOK\r\n}).
 *
 * <p>Redis returns simple strings for status replies like OK, PONG, etc.
 */
public class RespSimpleString {

    private final String value;

    public RespSimpleString(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    /** Convenience constant for the most common simple string. */
    public static final RespSimpleString OK = new RespSimpleString("OK");

    /** Convenience constant for PONG. */
    public static final RespSimpleString PONG = new RespSimpleString("PONG");
}
