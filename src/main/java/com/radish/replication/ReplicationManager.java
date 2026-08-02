package com.radish.replication;

import com.radish.command.CommandDispatcher;
import com.radish.persistence.RdbLoader;
import com.radish.protocol.RespCommand;
import com.radish.protocol.RespEncoder;
import com.radish.protocol.RespParser;
import com.radish.storage.InMemoryStorage;

import java.io.*;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages Leader-Follower Replication state, handshakes, and command streaming.
 */
public class ReplicationManager {

    private boolean isMaster = true;
    private String masterHost = null;
    private int masterPort = -1;
    private final String masterRunId = UUID.randomUUID().toString().replace("-", "");

    private final Set<OutputStream> replicaStreams = ConcurrentHashMap.newKeySet();
    private Socket masterSocket = null;
    private Thread followerThread = null;

    public boolean isMaster() {
        return isMaster;
    }

    public String getMasterHost() {
        return masterHost;
    }

    public int getMasterPort() {
        return masterPort;
    }

    public String getMasterRunId() {
        return masterRunId;
    }

    private final Set<java.nio.channels.SocketChannel> replicaChannels = ConcurrentHashMap.newKeySet();

    public int getConnectedReplicasCount() {
        return replicaChannels.size();
    }

    public void registerReplica(java.nio.channels.SocketChannel ch) {
        if (ch != null) {
            replicaChannels.add(ch);
            System.out.println("[REPLICATION] New replica registered. Total connected replicas: " + replicaChannels.size());
        }
    }

    public void unregisterReplica(java.nio.channels.SocketChannel ch) {
        if (ch != null) {
            replicaChannels.remove(ch);
            System.out.println("[REPLICATION] Replica unregistered. Total connected replicas: " + replicaChannels.size());
        }
    }

    /**
     * Broadcasts a mutating write command to all connected replicas.
     */
    public void broadcast(RespCommand command) {
        if (!isMaster || replicaChannels.isEmpty()) return;

        List<String> parts = new ArrayList<>();
        parts.add(command.getCommand());
        parts.addAll(command.getArguments());
        byte[] bytes = RespEncoder.encode(parts);
        ByteBuffer buffer = ByteBuffer.wrap(bytes);

        List<java.nio.channels.SocketChannel> failed = new ArrayList<>();
        for (java.nio.channels.SocketChannel ch : replicaChannels) {
            try {
                buffer.rewind();
                while (buffer.hasRemaining()) {
                    ch.write(buffer);
                }
            } catch (IOException e) {
                failed.add(ch);
            }
        }

        for (java.nio.channels.SocketChannel ch : failed) {
            unregisterReplica(ch);
        }
    }

    /**
     * Configures this instance as a replica of target masterHost:masterPort.
     */
    public synchronized void connectToMaster(String host, int port, int localListeningPort, InMemoryStorage storage, CommandDispatcher dispatcher) {
        detachFromMaster();

        this.isMaster = false;
        this.masterHost = host;
        this.masterPort = port;

        followerThread = new Thread(() -> runFollowerLoop(host, port, localListeningPort, storage, dispatcher), "Radish-Replica-Worker");
        followerThread.start();
    }

    /**
     * Promotes this instance back to master role.
     */
    public synchronized void detachFromMaster() {
        this.isMaster = true;
        this.masterHost = null;
        this.masterPort = -1;

        if (masterSocket != null && !masterSocket.isClosed()) {
            try {
                masterSocket.close();
            } catch (IOException ignored) {}
        }
        if (followerThread != null && followerThread.isAlive()) {
            followerThread.interrupt();
        }
        System.out.println("[REPLICATION] Promoted to MASTER role.");
    }

    private void runFollowerLoop(String host, int port, int localListeningPort, InMemoryStorage storage, CommandDispatcher dispatcher) {
        System.out.println("[REPLICATION] Connecting to Leader at " + host + ":" + port + "...");
        try {
            masterSocket = new Socket(host, port);
            masterSocket.setSoTimeout(30000); // 30s timeout
            InputStream in = masterSocket.getInputStream();
            OutputStream out = masterSocket.getOutputStream();

            // 1. PING Handshake
            out.write("*1\r\n$4\r\nPING\r\n".getBytes(StandardCharsets.UTF_8));
            out.flush();
            String pingResp = readLine(in);
            if (!pingResp.startsWith("+PONG")) {
                throw new IOException("Unexpected PING response from master: " + pingResp);
            }

            // 2. REPLCONF listening-port Handshake
            String replConfCmd = "*3\r\n$8\r\nREPLCONF\r\n$14\r\nlistening-port\r\n$" +
                    String.valueOf(localListeningPort).length() + "\r\n" + localListeningPort + "\r\n";
            out.write(replConfCmd.getBytes(StandardCharsets.UTF_8));
            out.flush();
            readLine(in); // expect +OK

            // 3. PSYNC Handshake
            out.write("*3\r\n$5\r\nPSYNC\r\n$1\r\n?\r\n$2\r\n-1\r\n".getBytes(StandardCharsets.UTF_8));
            out.flush();
            String psyncResp = readLine(in); // expect +FULLRESYNC <run_id> <offset>
            System.out.println("[REPLICATION] Master handshake: " + psyncResp);

            // 4. Read Full Resync RDB Payload ($<len>\r\n<rdb_bytes>)
            String lenLine = readLine(in);
            if (lenLine.startsWith("$")) {
                int rdbLen = Integer.parseInt(lenLine.substring(1));
                byte[] rdbBytes = new byte[rdbLen];
                int totalRead = 0;
                while (totalRead < rdbLen) {
                    int r = in.read(rdbBytes, totalRead, rdbLen - totalRead);
                    if (r == -1) break;
                    totalRead += r;
                }

                File tmpRdb = new File("replica_dump.rdb");
                try (FileOutputStream fos = new FileOutputStream(tmpRdb)) {
                    fos.write(rdbBytes);
                }

                storage.flushAll();
                new RdbLoader("replica_dump.rdb", storage).load();
                tmpRdb.delete();
                System.out.println("[REPLICATION] Full Resync complete. Replica dataset synchronized.");
            }

            // 5. Continuous Command Stream Loop
            RespParser parser = new RespParser();
            ByteBuffer buffer = ByteBuffer.allocate(65536);

            while (!isMaster && !masterSocket.isClosed()) {
                byte[] temp = new byte[8192];
                int count = in.read(temp);
                if (count == -1) break;

                buffer.put(temp, 0, count);
                buffer.flip();

                while (buffer.hasRemaining()) {
                    int startPos = buffer.position();
                    RespCommand cmd;
                    try {
                        cmd = parser.parse(buffer);
                    } catch (com.radish.protocol.ProtocolException pe) {
                        System.err.println("[REPLICATION] Malformed replication command frame: " + pe.getMessage());
                        buffer.clear();
                        break;
                    }
                    if (cmd == null) {
                        buffer.position(startPos);
                        break;
                    }
                    // Execute Leader command locally
                    dispatcher.dispatch(cmd);
                }
                buffer.compact();
            }

        } catch (Exception e) {
            if (!isMaster) {
                System.err.println("[REPLICATION] Replication link error: " + e.getMessage());
            }
        } finally {
            System.out.println("[REPLICATION] Replication connection ended.");
        }
    }

    private String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\r') {
                int next = in.read(); // '\n'
                break;
            }
            baos.write(b);
        }
        return baos.toString(StandardCharsets.UTF_8);
    }
}
