package com.radish.protocol;

/**
 * Wrapper for pre-formatted binary/RESP byte payloads.
 */
public class RespRawPayload {

    private final byte[] rawBytes;

    public RespRawPayload(byte[] rawBytes) {
        this.rawBytes = rawBytes;
    }

    public byte[] getRawBytes() {
        return rawBytes;
    }
}
