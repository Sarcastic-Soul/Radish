package com.radish.test;

import com.radish.config.ServerConfig;
import com.radish.protocol.ProtocolException;
import com.radish.protocol.RespCommand;
import com.radish.protocol.RespParser;
import com.radish.server.RadishServer;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Random;

public class FuzzTest {

    public static void main(String[] args) throws Exception {
        System.out.println("=== Starting Radish RESP Parser Fuzz Testing ===");

        testRandomByteFuzzing(100000);
        testCorruptedFrameMutations(50000);
        testTcpMalformedStreamHandling();

        System.out.println("✅ ALL FUZZ TESTING & EDGE-CASE TESTS PASSED!");
    }

    private static void testRandomByteFuzzing(int iterations) {
        System.out.println("  1. Fuzzing parser with " + iterations + " random byte payloads...");
        RespParser parser = new RespParser();
        Random random = new Random(42);

        int validCommands = 0;
        int incompleteFrames = 0;
        int protocolErrors = 0;

        for (int i = 0; i < iterations; i++) {
            int length = random.nextInt(2048) + 1;
            byte[] randomBytes = new byte[length];
            random.nextBytes(randomBytes);

            ByteBuffer buffer = ByteBuffer.wrap(randomBytes);
            try {
                RespCommand cmd = parser.parse(buffer);
                if (cmd != null) {
                    validCommands++;
                } else {
                    incompleteFrames++;
                }
            } catch (ProtocolException pe) {
                protocolErrors++;
            } catch (Throwable t) {
                throw new RuntimeException("Fuzz crash! Unexpected exception at iteration " + i + ": " + t.getClass().getName() + " - " + t.getMessage(), t);
            }
        }

        System.out.println("     ✓ Completed " + iterations + " random fuzz runs without crashes. (Valid: " + validCommands + ", Incomplete: " + incompleteFrames + ", ProtoErrors: " + protocolErrors + ")");
    }

    private static void testCorruptedFrameMutations(int iterations) {
        System.out.println("  2. Fuzzing parser with " + iterations + " corrupted valid RESP frames & bit flips...");
        RespParser parser = new RespParser();
        Random random = new Random(1337);

        String[] validTemplates = {
            "*3\r\n$3\r\nSET\r\n$3\r\nkey\r\n$5\r\nvalue\r\n",
            "*2\r\n$3\r\nGET\r\n$3\r\nkey\r\n",
            "*1\r\n$4\r\nPING\r\n",
            "%2\r\n$4\r\nname\r\n$6\r\nradish\r\n$4\r\nrole\r\n$6\r\nmaster\r\n",
            ":100\r\n",
            "+OK\r\n",
            "-ERR error message\r\n"
        };

        for (int i = 0; i < iterations; i++) {
            String template = validTemplates[random.nextInt(validTemplates.length)];
            byte[] bytes = template.getBytes(StandardCharsets.UTF_8);

            // Mutate bytes randomly
            int mutationType = random.nextInt(4);
            if (mutationType == 0) {
                // Truncate at random index
                int cut = random.nextInt(bytes.length);
                byte[] truncated = new byte[cut];
                System.arraycopy(bytes, 0, truncated, 0, cut);
                bytes = truncated;
            } else if (mutationType == 1 && bytes.length > 0) {
                // Flip random byte
                int idx = random.nextInt(bytes.length);
                bytes[idx] = (byte) random.nextInt(256);
            } else if (mutationType == 2) {
                // Prepend garbage
                byte[] garbage = new byte[random.nextInt(10) + 1];
                random.nextBytes(garbage);
                byte[] combined = new byte[garbage.length + bytes.length];
                System.arraycopy(garbage, 0, combined, 0, garbage.length);
                System.arraycopy(bytes, 0, combined, garbage.length, bytes.length);
                bytes = combined;
            }

            ByteBuffer buffer = ByteBuffer.wrap(bytes);
            try {
                parser.parse(buffer);
            } catch (ProtocolException pe) {
                // Expected on syntax corruption
            } catch (Throwable t) {
                throw new RuntimeException("Frame mutation crash at iteration " + i + ": " + t.getClass().getName() + " - " + t.getMessage(), t);
            }
        }

        System.out.println("     ✓ Completed " + iterations + " frame mutation runs without crashes.");
    }

    private static void testTcpMalformedStreamHandling() throws Exception {
        System.out.println("  3. Testing live TCP server handling of malformed pipelined streams...");

        int testPort = 6392;
        ServerConfig config = new ServerConfig();
        config.setPort(testPort);
        config.setAdminApiEnabled(false);
        config.setAofFilePath("fuzz_test.aof");
        config.setRdbFilePath("fuzz_test.rdb");

        RadishServer server = new RadishServer(config);
        new Thread(server::start, "Radish-Fuzz-Test").start();
        Thread.sleep(800);

        try (Socket socket = new Socket("127.0.0.1", testPort);
             OutputStream out = socket.getOutputStream();
             BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {

            // Send malformed pipeline: valid PING followed by invalid header *abc\r\n followed by SET
            String payload = "*1\r\n$4\r\nPING\r\n*abc\r\n*3\r\n$3\r\nSET\r\n$3\r\nfoo\r\n$3\r\nbar\r\n";
            out.write(payload.getBytes(StandardCharsets.UTF_8));
            out.flush();

            socket.setSoTimeout(2000);
            String line1 = reader.readLine();
            String line2 = reader.readLine();

            if (line1 == null || !line1.startsWith("+PONG")) {
                throw new RuntimeException("Expected +PONG for first command in pipeline, got: " + line1);
            }
            if (line2 == null || !line2.startsWith("-ERR Protocol error")) {
                throw new RuntimeException("Expected -ERR Protocol error for malformed frame, got: " + line2);
            }

            System.out.println("     ✓ Live TCP server correctly emitted '-ERR Protocol error' for malformed stream without freezing.");
        } finally {
            server.stop();
            new java.io.File("fuzz_test.aof").delete();
            new java.io.File("fuzz_test.rdb").delete();
        }
    }
}
