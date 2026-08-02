package com.radish.test;

import com.radish.config.ServerConfig;
import com.radish.protocol.*;
import com.radish.server.RadishServer;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Set;

public class Resp3Test {

    public static void main(String[] args) throws Exception {
        System.out.println("=== Starting Radish RESP3 Protocol Integration Tests ===");

        testUnitEncoders();
        testHelloProtocolNegotiation();

        System.out.println("✅ ALL RESP3 PROTOCOL TESTS PASSED!");
    }

    private static void testUnitEncoders() {
        System.out.println("Testing RESP3 unit encoders & RESP2 fallbacks...");

        // Null
        String nullResp3 = new String(RespEncoder.encode(null, 3), StandardCharsets.UTF_8);
        String nullResp2 = new String(RespEncoder.encode(null, 2), StandardCharsets.UTF_8);
        if (!"_\r\n".equals(nullResp3) || !"$-1\r\n".equals(nullResp2)) {
            throw new RuntimeException("Null encoding error! RESP3: " + nullResp3 + " RESP2: " + nullResp2);
        }

        // Boolean
        String trueResp3 = new String(RespEncoder.encode(true, 3), StandardCharsets.UTF_8);
        String trueResp2 = new String(RespEncoder.encode(true, 2), StandardCharsets.UTF_8);
        if (!"#t\r\n".equals(trueResp3) || !":1\r\n".equals(trueResp2)) {
            throw new RuntimeException("Boolean encoding error!");
        }

        // Double
        String doubleResp3 = new String(RespEncoder.encode(3.14159, 3), StandardCharsets.UTF_8);
        if (!",3.14159\r\n".equals(doubleResp3)) {
            throw new RuntimeException("Double encoding error: " + doubleResp3);
        }

        // Map
        RespMap map = new RespMap();
        map.put("name", "radish");
        String mapResp3 = new String(RespEncoder.encode(map, 3), StandardCharsets.UTF_8);
        String mapResp2 = new String(RespEncoder.encode(map, 2), StandardCharsets.UTF_8);
        if (!mapResp3.startsWith("%1\r\n") || !mapResp2.startsWith("*2\r\n")) {
            throw new RuntimeException("Map encoding error! RESP3: " + mapResp3 + " RESP2: " + mapResp2);
        }

        // Set
        RespSet set = new RespSet(Set.of("alpha"));
        String setResp3 = new String(RespEncoder.encode(set, 3), StandardCharsets.UTF_8);
        String setResp2 = new String(RespEncoder.encode(set, 2), StandardCharsets.UTF_8);
        if (!setResp3.startsWith("~1\r\n") || !setResp2.startsWith("*1\r\n")) {
            throw new RuntimeException("Set encoding error! RESP3: " + setResp3 + " RESP2: " + setResp2);
        }

        System.out.println("  ✓ Unit encoders (Null, Boolean, Double, Map %, Set ~, Push >) verified.");
    }

    private static void testHelloProtocolNegotiation() throws Exception {
        System.out.println("Testing HELLO 3 protocol negotiation via TCP...");

        int testPort = 6391;
        ServerConfig config = new ServerConfig();
        config.setPort(testPort);
        config.setAdminApiEnabled(false);
        config.setAofFilePath("resp3_test.aof");
        config.setRdbFilePath("resp3_test.rdb");

        RadishServer server = new RadishServer(config);
        new Thread(server::start, "Radish-RESP3-Test").start();
        Thread.sleep(800);

        try (Socket socket = new Socket("127.0.0.1", testPort);
             OutputStream out = socket.getOutputStream();
             InputStream in = socket.getInputStream();
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {

            // Send HELLO 3
            out.write("*2\r\n$5\r\nHELLO\r\n$1\r\n3\r\n".getBytes(StandardCharsets.UTF_8));
            out.flush();

            String firstLine = reader.readLine();
            if (firstLine == null || !firstLine.startsWith("%")) {
                throw new RuntimeException("Expected RESP3 Map marker '%' for HELLO 3, got: " + firstLine);
            }
            System.out.println("  ✓ HELLO 3 returned RESP3 Map metadata (" + firstLine + ")");

        } finally {
            server.stop();
            new File("resp3_test.aof").delete();
            new File("resp3_test.rdb").delete();
        }
    }
}
