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
    ARRAY('*'),

    /** RESP3 Null: _\r\n */
    NULL('_'),

    /** RESP3 Boolean: #t\r\n or #f\r\n */
    BOOLEAN('#'),

    /** RESP3 Double: ,3.14159\r\n */
    DOUBLE(','),

    /** RESP3 Map: %2\r\n... */
    MAP('%'),

    /** RESP3 Set: ~2\r\n... */
    SET('~'),

    /** RESP3 Push: >2\r\n... */
    PUSH('>'),

    /** RESP3 Verbatim String: =15\r\ntxt:some text\r\n */
    VERBATIM('='),

    /** RESP3 Blob Error: !21\r\nSYNTAXERR syntax error\r\n */
    BLOB_ERROR('!');

    private final char prefix;

    RespType(char prefix) {
        this.prefix = prefix;
    }

    public char getPrefix() {
        return prefix;
    }
}
