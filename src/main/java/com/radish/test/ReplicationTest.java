package com.radish.test;

import com.radish.config.ServerConfig;
import com.radish.server.RadishServer;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class ReplicationTest {

    public static void main(String[] args) throws Exception {
        System.out.println("=== Starting Radish Leader-Follower Replication Integration Tests ===");

        int masterPort = 6389;
        int followerPort = 6390;

        // 1. Start Master Server
        ServerConfig masterConfig = new ServerConfig();
        masterConfig.setPort(masterPort);
        masterConfig.setAdminApiEnabled(false);
        masterConfig.setAofFilePath("master_test.aof");
        masterConfig.setRdbFilePath("master_test.rdb");
        RadishServer masterServer = new RadishServer(masterConfig);
        new Thread(masterServer::start, "Radish-Master-Test").start();

        // 2. Start Follower Server
        ServerConfig followerConfig = new ServerConfig();
        followerConfig.setPort(followerPort);
        followerConfig.setAdminApiEnabled(false);
        followerConfig.setAofFilePath("follower_test.aof");
        followerConfig.setRdbFilePath("follower_test.rdb");
        RadishServer followerServer = new RadishServer(followerConfig);
        new Thread(followerServer::start, "Radish-Follower-Test").start();

        Thread.sleep(1000); // Allow servers to bind sockets

        try {
            // 3. Insert initial data into Master
            System.out.println("  1. Inserting initial data into Leader...");
            sendCmd(masterPort, "SET", "initialKey", "leaderData");
            sendCmd(masterPort, "LPUSH", "initialList", "item1", "item2");

            // 4. Configure Follower to replicate Leader (REPLICAOF 127.0.0.1 6389)
            System.out.println("  2. Issuing REPLICAOF 127.0.0.1 " + masterPort + " to Replica...");
            String replResp = sendCmd(followerPort, "REPLICAOF", "127.0.0.1", String.valueOf(masterPort));
            if (!replResp.startsWith("+OK")) {
                throw new RuntimeException("REPLICAOF failed with response: " + replResp);
            }

            // Sleep to complete handshake + RDB snapshot resync
            Thread.sleep(2000);

            // 5. Verify initial full resync data on Replica
            System.out.println("  3. Verifying initial dataset full resync on Replica...");
            String resyncVal = sendCmd(followerPort, "GET", "initialKey");
            if (!resyncVal.contains("leaderData")) {
                throw new RuntimeException("Replica failed full resync check! Got: " + resyncVal);
            }
            System.out.println("     ✓ Full Resync RDB load verified on Replica.");

            // 6. Execute live streaming commands on Leader
            System.out.println("  4. Streaming live write commands on Leader...");
            sendCmd(masterPort, "SET", "liveStreamKey", "streamData123");
            sendCmd(masterPort, "INCR", "streamCounter");

            // Sleep for command replication propagation
            Thread.sleep(800);

            // 7. Verify live command propagation on Replica
            System.out.println("  5. Verifying live command propagation on Replica...");
            String liveVal = sendCmd(followerPort, "GET", "liveStreamKey");
            String counterVal = sendCmd(followerPort, "GET", "streamCounter");

            if (!liveVal.contains("streamData123") || !counterVal.contains("1")) {
                throw new RuntimeException("Replica failed live command stream check! liveVal: " + liveVal + ", counterVal: " + counterVal);
            }
            System.out.println("     ✓ Real-time command streaming verified on Replica.");

            // 8. Test REPLICAOF NO ONE (Promotion)
            System.out.println("  6. Promoting Replica to Master via REPLICAOF NO ONE...");
            String promoteResp = sendCmd(followerPort, "REPLICAOF", "NO", "ONE");
            if (!promoteResp.startsWith("+OK")) {
                throw new RuntimeException("REPLICAOF NO ONE failed: " + promoteResp);
            }

            String infoResp = sendCmd(followerPort, "INFO");
            if (!infoResp.contains("role:master")) {
                throw new RuntimeException("Expected role:master after promotion, got: " + infoResp);
            }
            System.out.println("     ✓ Replica promotion to standalone Master verified.");

        } finally {
            masterServer.stop();
            followerServer.stop();

            new File("master_test.aof").delete();
            new File("master_test.rdb").delete();
            new File("follower_test.aof").delete();
            new File("follower_test.rdb").delete();
            new File("replica_dump.rdb").delete();
        }

        System.out.println("✅ ALL LEADER-FOLLOWER REPLICATION TESTS PASSED!");
    }

    private static String sendCmd(int port, String command, String... args) throws IOException {
        try (Socket socket = new Socket("127.0.0.1", port);
             OutputStream out = socket.getOutputStream();
             InputStream in = socket.getInputStream();
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {

            StringBuilder sb = new StringBuilder();
            sb.append("*").append(args.length + 1).append("\r\n");
            sb.append("$").append(command.length()).append("\r\n").append(command).append("\r\n");
            for (String arg : args) {
                sb.append("$").append(arg.getBytes(StandardCharsets.UTF_8).length).append("\r\n").append(arg).append("\r\n");
            }

            out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            out.flush();

            StringBuilder resp = new StringBuilder();
            String line;
            socket.setSoTimeout(2000);
            while ((line = reader.readLine()) != null) {
                resp.append(line).append("\n");
                if (!reader.ready()) break;
            }
            return resp.toString();
        }
    }
}
