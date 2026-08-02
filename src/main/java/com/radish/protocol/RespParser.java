package com.radish.protocol;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Robust non-blocking RESP2 and RESP3 parser.
 *
 * <p>Differentiates incomplete data frames (returns {@code null} to wait for more TCP bytes)
 * from protocol syntax errors (throws {@link ProtocolException}).
 */
public class RespParser {

    public static final int MAX_BULK_SIZE = 512 * 1024 * 1024; // 512MB
    public static final int MAX_ARRAY_ELEMENTS = 1000000;      // 1,000,000 elements

    public RespCommand parse(ByteBuffer buffer) throws ProtocolException {
        buffer.mark();
        String line = readLine(buffer);
        if (line == null) {
            buffer.reset();
            return null; // Incomplete line, wait for more data
        }
        if (line.isEmpty()) {
            buffer.mark();
            return parse(buffer);
        }

        char type = line.charAt(0);
        if (type == RespType.ARRAY.getPrefix() || type == RespType.PUSH.getPrefix()) {
            RespCommand cmd = parseArray(line, buffer);
            if (cmd == null) {
                buffer.reset();
                return null; // Incomplete array payload, wait for more bytes
            }
            return cmd;
        } else if (type == RespType.BULK_STRING.getPrefix() || type == RespType.SIMPLE_STRING.getPrefix() || type == RespType.INTEGER.getPrefix()) {
            return parseInline(line);
        } else {
            // Check if it's an inline command string (e.g. "PING\r\n" or "SET foo bar\r\n")
            if (Character.isLetterOrDigit(type)) {
                return parseInline(line);
            }
            throw new ProtocolException("Protocol error: unknown prefix '" + type + "'");
        }
    }

    private RespCommand parseArray(String header, ByteBuffer buffer) throws ProtocolException {
        int count;
        try {
            count = Integer.parseInt(header.substring(1));
        } catch (NumberFormatException e) {
            throw new ProtocolException("Protocol error: invalid multibulk length '" + header.substring(1) + "'");
        }

        if (count < -1 || count > MAX_ARRAY_ELEMENTS) {
            throw new ProtocolException("Protocol error: invalid multibulk length " + count);
        }

        if (count <= 0) return null;

        List<String> parts = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String bulkHeader = readLine(buffer);
            if (bulkHeader == null) return null; // Incomplete, need more bytes

            char bulkType = bulkHeader.charAt(0);
            if (bulkType != RespType.BULK_STRING.getPrefix() && bulkType != RespType.SIMPLE_STRING.getPrefix()) {
                throw new ProtocolException("Protocol error: expected '$' or '+' prefix, got '" + bulkType + "'");
            }

            if (bulkType == RespType.SIMPLE_STRING.getPrefix()) {
                parts.add(bulkHeader.substring(1));
                continue;
            }

            int length;
            try {
                length = Integer.parseInt(bulkHeader.substring(1));
            } catch (NumberFormatException e) {
                throw new ProtocolException("Protocol error: invalid bulk length '" + bulkHeader.substring(1) + "'");
            }

            if (length < -1 || length > MAX_BULK_SIZE) {
                throw new ProtocolException("Protocol error: invalid bulk length " + length);
            }

            if (length == -1) {
                parts.add(null);
            } else {
                if (buffer.remaining() < length + 2) {
                    return null; // Incomplete data bytes or CRLF
                }
                byte[] data = new byte[length];
                buffer.get(data);
                if (buffer.get() != '\r' || buffer.get() != '\n') {
                    throw new ProtocolException("Protocol error: expected CRLF after bulk string payload");
                }
                parts.add(new String(data, StandardCharsets.UTF_8));
            }
        }

        if (parts.isEmpty() || parts.get(0) == null) {
            throw new ProtocolException("Protocol error: empty command or null command name");
        }

        return new RespCommand(parts.get(0), parts.subList(1, parts.size()));
    }

    private RespCommand parseInline(String line) {
        String[] parts = line.trim().split("\\s+");
        List<String> args = new ArrayList<>();
        for (int i = 1; i < parts.length; i++) {
            args.add(parts[i]);
        }
        return new RespCommand(parts[0], args);
    }

    private String readLine(ByteBuffer buffer) {
        int oldPos = buffer.position();
        for (int i = oldPos; i < buffer.limit() - 1; i++) {
            if (buffer.get(i) == '\r' && buffer.get(i + 1) == '\n') {
                int length = i - oldPos;
                byte[] bytes = new byte[length];
                buffer.get(bytes); // advance position
                buffer.get(); // consume \r
                buffer.get(); // consume \n
                return new String(bytes, StandardCharsets.UTF_8);
            }
        }
        return null;
    }
}
