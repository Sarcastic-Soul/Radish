package com.radish.config;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;

/**
 * Parses standard Redis-compatible configuration files (e.g. radish.conf or redis.conf).
 */
public class ConfigFileParser {

    public static ServerConfig parse(File configFile) throws IOException {
        ServerConfig config = new ServerConfig();
        if (!configFile.exists()) {
            throw new IOException("Config file not found: " + configFile.getAbsolutePath());
        }

        try (BufferedReader reader = new BufferedReader(new FileReader(configFile))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;

                String[] parts = line.split("\\s+", 3);
                if (parts.length < 2) continue;

                String key = parts[0].toLowerCase();
                String value = parts[1];

                switch (key) {
                    case "port":
                        config.setPort(Integer.parseInt(value));
                        break;
                    case "appendonly":
                        config.setAofEnabled(parseBoolean(value));
                        break;
                    case "appendfilename":
                        config.setAofFilePath(value);
                        break;
                    case "rdb-enabled":
                    case "rdbenabled":
                        config.setRdbEnabled(parseBoolean(value));
                        break;
                    case "dbfilename":
                        config.setRdbFilePath(value);
                        break;
                    case "maxkeys":
                        config.setMaxKeys(Integer.parseInt(value));
                        break;
                    case "replicaof":
                    case "slaveof":
                        if (parts.length >= 3) {
                            config.setMasterHost(value);
                            config.setMasterPort(Integer.parseInt(parts[2]));
                        }
                        break;
                    case "tls-port":
                        config.setTlsPort(Integer.parseInt(value));
                        break;
                    case "tls-keystore":
                    case "tls-keystore-path":
                        config.setTlsKeyStorePath(value);
                        break;
                    case "tls-keystore-password":
                        config.setTlsKeyStorePassword(value);
                        break;
                    case "admin-api-enabled":
                        config.setAdminApiEnabled(parseBoolean(value));
                        break;
                    case "admin-api-port":
                        config.setAdminApiPort(Integer.parseInt(value));
                        break;
                }
            }
        }
        return config;
    }

    private static boolean parseBoolean(String value) {
        return value.equalsIgnoreCase("yes") || value.equalsIgnoreCase("true") || value.equals("1");
    }
}
