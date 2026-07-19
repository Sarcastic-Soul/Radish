package com.radish.cli;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;

/**
 * Custom interactive CLI for Radish.
 * Features:
 * - Colorized output formatting
 * - Basic history (view with `history`, run with `!N`)
 * - Watch mode (`watch <seconds> <command...>`)
 */
public class RadishCli {
    private static final String RESET = "\u001B[0m";
    private static final String GREEN = "\u001B[32m";
    private static final String RED = "\u001B[31m";
    private static final String CYAN = "\u001B[36m";
    private static final String YELLOW = "\u001B[33m";
    private static final String MAGENTA = "\u001B[35m";
    private static final String BOLD = "\u001B[1m";

    private final String host;
    private final int port;
    private final List<String> history = new ArrayList<>();

    public RadishCli(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public void start() {
        System.out.println(MAGENTA + BOLD + "Welcome to Radish CLI 3.0" + RESET);
        System.out.println(YELLOW + "Connected to " + host + ":" + port + RESET);
        System.out.println("Type 'help' for client commands, or any Redis command.");

        try (Scanner scanner = new Scanner(System.in)) {
            while (true) {
                System.out.print(CYAN + host + ":" + port + "> " + RESET);
                if (!scanner.hasNextLine()) break;
                String line = scanner.nextLine().trim();
                
                if (line.isEmpty()) continue;
                
                if (!handleClientCommand(line)) {
                    history.add(line);
                    execute(line);
                }
            }
        }
    }

    private boolean handleClientCommand(String line) {
        String lower = line.toLowerCase();
        
        if (lower.equals("quit") || lower.equals("exit")) {
            System.out.println("Bye!");
            System.exit(0);
        }
        
        if (lower.equals("help")) {
            System.out.println(YELLOW + "Client commands:" + RESET);
            System.out.println("  " + GREEN + "history" + RESET + "                 - View command history");
            System.out.println("  " + GREEN + "!<number>" + RESET + "               - Execute command from history");
            System.out.println("  " + GREEN + "watch <secs> <command>" + RESET + "  - Run a command periodically");
            System.out.println("  " + GREEN + "clear" + RESET + "                   - Clear screen");
            System.out.println("  " + GREEN + "quit / exit" + RESET + "             - Exit CLI");
            return true;
        }

        if (lower.equals("history")) {
            for (int i = 0; i < history.size(); i++) {
                System.out.println(String.format("  %4d  %s", i + 1, history.get(i)));
            }
            return true;
        }
        
        if (lower.equals("clear")) {
            System.out.print("\033[H\033[2J");
            System.out.flush();
            return true;
        }

        if (lower.startsWith("!")) {
            try {
                int index = Integer.parseInt(line.substring(1)) - 1;
                if (index >= 0 && index < history.size()) {
                    String cmd = history.get(index);
                    System.out.println(CYAN + host + ":" + port + "> " + RESET + cmd);
                    history.add(cmd);
                    execute(cmd);
                } else {
                    System.out.println(RED + "(error) event not found" + RESET);
                }
            } catch (NumberFormatException e) {
                System.out.println(RED + "(error) invalid history format" + RESET);
            }
            return true;
        }

        if (lower.startsWith("watch ")) {
            String[] parts = line.split(" ", 3);
            if (parts.length < 3) {
                System.out.println(RED + "(error) Usage: watch <seconds> <command>" + RESET);
                return true;
            }
            try {
                int secs = Integer.parseInt(parts[1]);
                String cmd = parts[2];
                history.add(line);
                System.out.println(YELLOW + "Watching every " + secs + "s. Press Ctrl+C to exit." + RESET);
                while (true) {
                    System.out.print("\033[H\033[2J");
                    System.out.flush();
                    System.out.println(CYAN + "Every " + secs + "s: " + RESET + cmd);
                    System.out.println();
                    execute(cmd);
                    Thread.sleep(secs * 1000L);
                }
            } catch (NumberFormatException e) {
                System.out.println(RED + "(error) invalid interval" + RESET);
            } catch (InterruptedException e) {
                // Exit watch mode
            }
            return true;
        }

        return false;
    }

    private void execute(String line) {
        // Parse line respecting quotes
        List<String> args = new ArrayList<>();
        StringBuilder curr = new StringBuilder();
        boolean inQuotes = false;
        
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ' ' && !inQuotes) {
                if (curr.length() > 0) {
                    args.add(curr.toString());
                    curr = new StringBuilder();
                }
            } else {
                curr.append(c);
            }
        }
        if (curr.length() > 0) args.add(curr.toString());
        
        try (Socket socket = new Socket(host, port)) {
            socket.setSoTimeout(10000); // 10s timeout
            OutputStream out = socket.getOutputStream();
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            
            // Build RESP array
            StringBuilder req = new StringBuilder();
            req.append("*").append(args.size()).append("\r\n");
            for (String arg : args) {
                byte[] bytes = arg.getBytes(StandardCharsets.UTF_8);
                req.append("$").append(bytes.length).append("\r\n").append(arg).append("\r\n");
            }
            
            out.write(req.toString().getBytes(StandardCharsets.UTF_8));
            out.flush();
            
            // For SUBSCRIBE, block and read continuously
            if (args.get(0).equalsIgnoreCase("SUBSCRIBE")) {
                System.out.println(YELLOW + "Reading messages... (Press Ctrl+C to quit)" + RESET);
                while (true) {
                    parseResponse(in, 0);
                }
            } else {
                parseResponse(in, 0);
            }
            
        } catch (IOException e) {
            System.out.println(RED + "Could not connect to Redis at " + host + ":" + port + RESET);
        }
    }
    
    private void parseResponse(BufferedReader in, int indentLevel) throws IOException {
        String line = in.readLine();
        if (line == null) {
            System.out.println(RED + "(connection closed)" + RESET);
            return;
        }
        
        String indent = "  ".repeat(indentLevel);
        char type = line.charAt(0);
        String content = line.substring(1);
        
        switch (type) {
            case '+': // Simple String
                System.out.println(indent + GREEN + content + RESET);
                break;
            case '-': // Error
                System.out.println(indent + RED + "(error) " + content + RESET);
                break;
            case ':': // Integer
                System.out.println(indent + YELLOW + "(integer) " + content + RESET);
                break;
            case '$': // Bulk String
                int len = Integer.parseInt(content);
                if (len == -1) {
                    System.out.println(indent + "(nil)");
                } else {
                    char[] buf = new char[len];
                    int read = 0;
                    while (read < len) {
                        int count = in.read(buf, read, len - read);
                        if (count < 0) break;
                        read += count;
                    }
                    in.readLine(); // consume \r\n
                    System.out.println(indent + GREEN + "\"" + new String(buf) + "\"" + RESET);
                }
                break;
            case '*': // Array
                int count = Integer.parseInt(content);
                if (count == -1) {
                    System.out.println(indent + "(nil)");
                } else if (count == 0) {
                    System.out.println(indent + "(empty array)");
                } else {
                    for (int i = 0; i < count; i++) {
                        System.out.print(indent + (i + 1) + ") ");
                        parseResponse(in, indentLevel + 1);
                    }
                }
                break;
            default:
                System.out.println(indent + line);
        }
    }
}
