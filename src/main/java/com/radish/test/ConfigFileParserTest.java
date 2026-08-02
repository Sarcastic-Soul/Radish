package com.radish.test;

import com.radish.config.ConfigFileParser;
import com.radish.config.ServerConfig;

import java.io.File;
import java.io.FileWriter;

public class ConfigFileParserTest {

    public static void main(String[] args) throws Exception {
        System.out.println("=== Starting ConfigFileParser Integration Tests ===");

        File testConf = new File("test_radish.conf");
        try (FileWriter writer = new FileWriter(testConf)) {
            writer.write("# Radish Test Config\n");
            writer.write("port 7000\n");
            writer.write("appendonly yes\n");
            writer.write("appendfilename custom.aof\n");
            writer.write("rdb-enabled yes\n");
            writer.write("dbfilename custom.rdb\n");
            writer.write("maxkeys 5000\n");
            writer.write("replicaof 127.0.0.1 6389\n");
            writer.write("tls-port 7001\n");
            writer.write("admin-api-port 7002\n");
        }

        try {
            ServerConfig config = ConfigFileParser.parse(testConf);

            if (config.getPort() != 7000) throw new RuntimeException("Port config mismatch: " + config.getPort());
            if (!config.isAofEnabled()) throw new RuntimeException("AOF enabled mismatch");
            if (!"custom.aof".equals(config.getAofFilePath())) throw new RuntimeException("AOF path mismatch");
            if (!config.isRdbEnabled()) throw new RuntimeException("RDB enabled mismatch");
            if (!"custom.rdb".equals(config.getRdbFilePath())) throw new RuntimeException("RDB path mismatch");
            if (config.getMaxKeys() != 5000) throw new RuntimeException("MaxKeys mismatch: " + config.getMaxKeys());
            if (!"127.0.0.1".equals(config.getMasterHost()) || config.getMasterPort() != 6389) throw new RuntimeException("ReplicaOf mismatch");
            if (config.getTlsPort() != 7001) throw new RuntimeException("TLS port mismatch");
            if (config.getAdminApiPort() != 7002) throw new RuntimeException("Admin API port mismatch");

            System.out.println("  ✓ All radish.conf config options parsed and mapped correctly.");
        } finally {
            testConf.delete();
        }

        System.out.println("✅ ALL CONFIG FILE PARSER TESTS PASSED!");
    }
}
