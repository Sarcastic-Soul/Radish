package com.radish.protocol;

/**
 * Wrapper that tells the encoder to emit a RESP Error ({@code -ERR message\r\n}).
 */
public class RespError {

    private final String message;

    public RespError(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }

    /** Creates a standard ERR-prefixed error. */
    public static RespError err(String detail) {
        return new RespError("ERR " + detail);
    }

    /** Creates a wrong-number-of-arguments error matching Redis format. */
    public static RespError wrongNumberOfArguments(String command) {
        return new RespError("ERR wrong number of arguments for '" + command.toLowerCase() + "' command");
    }
}
