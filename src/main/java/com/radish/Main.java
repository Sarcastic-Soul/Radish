package com.radish;

import com.radish.server.RadishServer;
import com.radish.config.ServerConfig;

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

        // Allow port override via command-line argument
        if (args.length >= 1) {
            try {
                config.setPort(Integer.parseInt(args[0]));
            } catch (NumberFormatException e) {
                System.err.println("Invalid port number: " + args[0]);
                System.exit(1);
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
