package com.radish.protocol;

/**
 * RESP data type markers.
 *
 * @see <a href="https://redis.io/docs/reference/protocol-spec/">RESP protocol spec</a>
 */
public enum RespType {

    /** Simple string: +OK\r\n */
    SIMPLE_STRING('+'),

    /** Error: -ERR message\r\n */
    ERROR('-'),

    /** Integer: :1\r\n */
    INTEGER(':'),

    /** Bulk string: $5\r\nhello\r\n */
    BULK_STRING('$'),

    /** Array: *2\r\n... */
    ARRAY('*');

    private final char prefix;

    RespType(char prefix) {
        this.prefix = prefix;
    }

    public char getPrefix() {
        return prefix;
    }
}
