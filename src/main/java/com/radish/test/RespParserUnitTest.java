package com.radish.test;

import com.radish.protocol.ProtocolException;
import com.radish.protocol.RespCommand;
import com.radish.protocol.RespParser;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class RespParserUnitTest {

    public static void main(String[] args) throws Exception {
        System.out.println("=== Starting RESP Parser Unit Tests ===");

        testByteByBytePartialFrameFeeding();
        testSplitBulkStringPayload();
        testPipelinedCommandsSingleBuffer();
        testProtocolExceptionSyntaxErrors();

        System.out.println("✅ ALL RESP PARSER UNIT TESTS PASSED!");
    }

    private static void testByteByBytePartialFrameFeeding() throws Exception {
        System.out.println("  1. Testing Byte-by-Byte Partial Frame Feeding...");
        RespParser parser = new RespParser();
        String fullFrame = "*3\r\n$3\r\nSET\r\n$3\r\nfoo\r\n$3\r\nbar\r\n";
        byte[] bytes = fullFrame.getBytes(StandardCharsets.UTF_8);

        ByteBuffer readBuffer = ByteBuffer.allocate(1024);
        RespCommand cmd = null;

        for (int i = 0; i < bytes.length; i++) {
            readBuffer.put(bytes[i]);
            readBuffer.flip();
            
            cmd = parser.parse(readBuffer);
            if (i < bytes.length - 1) {
                if (cmd != null) {
                    throw new RuntimeException("Parser returned command prematurely at byte index " + i);
                }
                readBuffer.compact();
            }
        }

        if (cmd == null || !"SET".equals(cmd.getCommand()) || !List.of("foo", "bar").equals(cmd.getArguments())) {
            throw new RuntimeException("Failed to parse complete frame on last byte! Got: " + cmd);
        }
        System.out.println("     ✓ Byte-by-byte non-blocking parse resumption verified.");
    }

    private static void testSplitBulkStringPayload() throws Exception {
        System.out.println("  2. Testing Split Bulk String Payload across reads...");
        RespParser parser = new RespParser();
        ByteBuffer buffer = ByteBuffer.allocate(1024);

        // First read: incomplete bulk string
        buffer.put("*2\r\n$3\r\nGET\r\n$10\r\nhello".getBytes(StandardCharsets.UTF_8));
        buffer.flip();
        RespCommand cmd1 = parser.parse(buffer);
        if (cmd1 != null) {
            throw new RuntimeException("Expected null for incomplete bulk payload, got: " + cmd1);
        }

        // Second read: append remaining payload + CRLF
        buffer.compact();
        buffer.put("world\r\n".getBytes(StandardCharsets.UTF_8));
        buffer.flip();

        RespCommand cmd2 = parser.parse(buffer);
        if (cmd2 == null || !"helloworld".equals(cmd2.getArguments().get(0))) {
            throw new RuntimeException("Failed to parse split bulk string payload! Got: " + cmd2);
        }
        System.out.println("     ✓ Split bulk string payload correctly accumulated and parsed.");
    }

    private static void testPipelinedCommandsSingleBuffer() throws Exception {
        System.out.println("  3. Testing Pipelined Commands in single Buffer...");
        RespParser parser = new RespParser();
        String pipeline = "*1\r\n$4\r\nPING\r\n*2\r\n$3\r\nGET\r\n$4\r\nuser\r\n";
        ByteBuffer buffer = ByteBuffer.wrap(pipeline.getBytes(StandardCharsets.UTF_8));

        RespCommand cmd1 = parser.parse(buffer);
        RespCommand cmd2 = parser.parse(buffer);

        if (cmd1 == null || !"PING".equals(cmd1.getCommand())) {
            throw new RuntimeException("First pipelined command failed! Got: " + cmd1);
        }
        if (cmd2 == null || !"GET".equals(cmd2.getCommand()) || !"user".equals(cmd2.getArguments().get(0))) {
            throw new RuntimeException("Second pipelined command failed! Got: " + cmd2);
        }
        System.out.println("     ✓ Pipelined commands in single buffer sequentially parsed.");
    }

    private static void testProtocolExceptionSyntaxErrors() {
        System.out.println("  4. Testing ProtocolException on Syntax Errors...");
        RespParser parser = new RespParser();

        // 1. Invalid multibulk count
        try {
            parser.parse(ByteBuffer.wrap("*abc\r\n".getBytes(StandardCharsets.UTF_8)));
            throw new RuntimeException("Expected ProtocolException for *abc");
        } catch (ProtocolException expected) {
            // Expected
        }

        // 2. Invalid bulk length
        try {
            parser.parse(ByteBuffer.wrap("*1\r\n$xyz\r\n".getBytes(StandardCharsets.UTF_8)));
            throw new RuntimeException("Expected ProtocolException for $xyz");
        } catch (ProtocolException expected) {
            // Expected
        }

        // 3. Oversized bulk length (> 512MB)
        try {
            parser.parse(ByteBuffer.wrap("*1\r\n$999999999\r\n".getBytes(StandardCharsets.UTF_8)));
            throw new RuntimeException("Expected ProtocolException for oversized bulk length");
        } catch (ProtocolException expected) {
            // Expected
        }

        System.out.println("     ✓ ProtocolException syntax and boundary checks verified.");
    }
}
