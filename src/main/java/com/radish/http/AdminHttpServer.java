package com.radish.http;

import com.radish.server.ConnectionManager;
import com.radish.storage.InMemoryStorage;
import com.radish.storage.StorageEngine;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Minimal embedded HTTP server exposing a JSON admin API.
 *
 * <p>Endpoints:
 * <ul>
 *   <li>GET /keys    — list all key names</li>
 *   <li>GET /stats   — server statistics</li>
 *   <li>GET /memory  — JVM memory usage</li>
 *   <li>GET /clients — active client count</li>
 * </ul>
 *
 * <p>Runs on a separate port (default 6380) from the Redis protocol port.
 * Uses raw sockets with a hand-rolled HTTP/1.0 response — no external dependencies.
 */
public class AdminHttpServer {

    private final int port;
    private final StorageEngine storage;
    private final ConnectionManager connectionManager;
    private final ExecutorService threadPool = Executors.newFixedThreadPool(4);
    private final AtomicBoolean running = new AtomicBoolean(false);
    private ServerSocket serverSocket;

    public AdminHttpServer(int port, StorageEngine storage, ConnectionManager connectionManager) {
        this.port = port;
        this.storage = storage;
        this.connectionManager = connectionManager;
    }

    public void start() {
        new Thread(() -> {
            try {
                serverSocket = new ServerSocket(port);
                running.set(true);
                System.out.println("[Admin HTTP] API started on http://localhost:" + port);

                while (running.get()) {
                    try {
                        Socket client = serverSocket.accept();
                        threadPool.submit(() -> handle(client));
                    } catch (IOException e) {
                        if (running.get()) System.err.println("[Admin HTTP] Accept error: " + e.getMessage());
                    }
                }
            } catch (IOException e) {
                System.err.println("[Admin HTTP] Failed to start: " + e.getMessage());
            }
        }, "radish-admin-http").start();
    }

    public void stop() {
        running.set(false);
        threadPool.shutdownNow();
        try {
            if (serverSocket != null) serverSocket.close();
        } catch (IOException e) { /* ignore */ }
    }

    private void handle(Socket client) {
        try (
            BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream()));
            OutputStream out = client.getOutputStream()
        ) {
            String requestLine = in.readLine();
            if (requestLine == null) return;

            String[] parts = requestLine.split(" ");
            if (parts.length < 2) return;
            String path = parts[1];

            String cleanPath = path.contains("?") ? path.substring(0, path.indexOf('?')) : path;
            
            byte[] bodyBytes;
            String contentType;

            switch (cleanPath) {
                case "/keys":
                    bodyBytes = keysJson().getBytes(StandardCharsets.UTF_8);
                    contentType = "application/json";
                    break;
                case "/stats":
                    bodyBytes = statsJson().getBytes(StandardCharsets.UTF_8);
                    contentType = "application/json";
                    break;
                case "/memory":
                    bodyBytes = memoryJson().getBytes(StandardCharsets.UTF_8);
                    contentType = "application/json";
                    break;
                case "/clients":
                    bodyBytes = clientsJson().getBytes(StandardCharsets.UTF_8);
                    contentType = "application/json";
                    break;
                case "/":
                case "/dashboard":
                default:
                    bodyBytes = DashboardUI.HTML.getBytes(StandardCharsets.UTF_8);
                    contentType = "text/html; charset=utf-8";
                    break;
            }

            String header = "HTTP/1.0 200 OK\r\n" +
                            "Content-Type: " + contentType + "\r\n" +
                            "Access-Control-Allow-Origin: *\r\n" +
                            "Content-Length: " + bodyBytes.length + "\r\n" +
                            "Connection: close\r\n\r\n";
            
            out.write(header.getBytes(StandardCharsets.UTF_8));
            out.write(bodyBytes);
            out.flush();
        } catch (IOException e) {
            // Ignore client errors
        } finally {
            try { client.close(); } catch (IOException e) { /* ignore */ }
        }
    }



    private String keysJson() {
        Set<String> keys = storage.keys("*");
        List<String> sorted = new ArrayList<>(keys);
        Collections.sort(sorted);
        StringBuilder sb = new StringBuilder("{\"keys\":[");
        for (int i = 0; i < sorted.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append("\"").append(escapeJson(sorted.get(i))).append("\"");
        }
        sb.append("],\"count\":").append(sorted.size()).append("}");
        return sb.toString();
    }

    private String statsJson() {
        Map<String, String> info = storage.info();
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, String> e : info.entrySet()) {
            if (!first) sb.append(",");
            sb.append("\"").append(e.getKey()).append("\":\"").append(escapeJson(e.getValue())).append("\"");
            first = false;
        }
        sb.append("}");
        return sb.toString();
    }

    private String memoryJson() {
        Runtime rt = Runtime.getRuntime();
        long total = rt.totalMemory();
        long free  = rt.freeMemory();
        long used  = total - free;
        long max   = rt.maxMemory();
        return String.format(
            "{\"used_bytes\":%d,\"free_bytes\":%d,\"total_bytes\":%d,\"max_bytes\":%d,\"used_mb\":%.2f}",
            used, free, total, max, used / (1024.0 * 1024)
        );
    }

    private String clientsJson() {
        return String.format("{\"active_clients\":%d}", connectionManager.getActiveCount());
    }



    private String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
