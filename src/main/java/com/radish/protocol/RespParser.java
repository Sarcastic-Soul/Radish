package com.radish.protocol;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Parses raw bytes from a ByteBuffer into {@link RespCommand} objects.
 * Designed for non-blocking NIO: if a command is incomplete, it returns null
 * and resets the buffer's position.
 */
public class RespParser {

    public RespCommand parse(ByteBuffer buffer) {
        buffer.mark();
        try {
            String line = readLine(buffer);
            if (line == null) {
                buffer.reset();
                return null;
            }
            if (line.isEmpty()) { 
                buffer.mark();
                return parse(buffer); 
            }
            
            char type = line.charAt(0);
            if (type == RespType.ARRAY.getPrefix()) {
                RespCommand cmd = parseArray(line, buffer);
                if (cmd == null) {
                    buffer.reset();
                    return null;
                }
                return cmd;
            } else {
                return parseInline(line);
            }
        } catch (Exception e) {
            buffer.reset();
            return null;
        }
    }

    private RespCommand parseArray(String header, ByteBuffer buffer) {
        int count = Integer.parseInt(header.substring(1));
        if (count <= 0) return null;
        
        List<String> parts = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String bulkHeader = readLine(buffer);
            if (bulkHeader == null) return null;
            if (bulkHeader.charAt(0) != RespType.BULK_STRING.getPrefix()) return null;
            
            int length = Integer.parseInt(bulkHeader.substring(1));
            if (length == -1) {
                parts.add(null);
            } else {
                if (buffer.remaining() < length + 2) return null; // need data + \r\n
                byte[] data = new byte[length];
                buffer.get(data);
                if (buffer.get() != '\r' || buffer.get() != '\n') return null;
                parts.add(new String(data, StandardCharsets.UTF_8));
            }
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
