package com.radish;

import com.radish.config.ConfigFileParser;
import com.radish.config.ServerConfig;
import com.radish.server.RadishServer;

import java.io.File;
import java.io.IOException;

/**
 * Entry point for the Radish server.
 *
 * Wires together the server config and starts the TCP listener.
 */
public class Main {

    public static void main(String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("cli")) {
            String host = "127.0.0.1";
            int port = 6379;
            if (args.length >= 3 && args[1].equals("-p")) {
                port = Integer.parseInt(args[2]);
            } else if (args.length >= 3 && args[1].equals("-h")) {
                host = args[2];
                if (args.length >= 5 && args[3].equals("-p")) {
                    port = Integer.parseInt(args[4]);
                }
            }
            new com.radish.cli.RadishCli(host, port).start();
            return;
        }

        ServerConfig config = new ServerConfig();

        if (args.length >= 1) {
            File file = new File(args[0]);
            if (file.exists() && (args[0].endsWith(".conf") || file.isFile())) {
                try {
                    System.out.println("[CONFIG] Loading configuration from file: " + file.getAbsolutePath());
                    config = ConfigFileParser.parse(file);
                } catch (IOException e) {
                    System.err.println("[CONFIG] Failed to parse config file: " + e.getMessage());
                    System.exit(1);
                }
            } else {
                try {
                    config.setPort(Integer.parseInt(args[0]));
                } catch (NumberFormatException e) {
                    System.err.println("Invalid port or config file path: " + args[0]);
                    System.exit(1);
                }
            }
        } else {
            File defaultConfig = new File("radish.conf");
            if (defaultConfig.exists()) {
                try {
                    System.out.println("[CONFIG] Loading default configuration file: radish.conf");
                    config = ConfigFileParser.parse(defaultConfig);
                } catch (IOException e) {
                    System.err.println("[CONFIG] Failed to parse radish.conf: " + e.getMessage());
                }
            }
        }

        RadishServer server = new RadishServer(config);

        // Graceful shutdown on Ctrl+C
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\nShutting down Radish...");
            server.stop();
        }));

        server.start();
    }
}
