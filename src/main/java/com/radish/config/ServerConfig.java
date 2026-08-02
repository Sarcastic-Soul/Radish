package com.radish.config;

/**
 * Holds server-wide configuration.
 *
 * Defaults match standard Redis: port 6379, backlog 128.
 */
public class ServerConfig {

    private int port = 6379;
    private int backlog = 128;

    // AOF persistence
    private boolean aofEnabled = true;
    private String aofFilePath = "radish.aof";

    // RDB snapshot persistence
    private boolean rdbEnabled = true;
    private String rdbFilePath = "dump.rdb";

    // Active expiry
    private int expiryDaemonIntervalSeconds = 10;

    // HTTP admin API
    private boolean adminApiEnabled = true;
    private int adminApiPort = 6380;

    // LRU Eviction
    private int maxKeys = -1; // -1 means no limit

    // Replication
    private String masterHost = null; // null means standalone/master
    private int masterPort = -1;

    // TLS / SSL Encryption
    private int tlsPort = -1; // -1 means TLS disabled
    private String tlsKeyStorePath = null;
    private String tlsKeyStorePassword = null;

    // Getters & Setters

    public int getMaxKeys() { return maxKeys; }
    public void setMaxKeys(int maxKeys) { this.maxKeys = maxKeys; }

    public int getPort() { return port; }
    public void setPort(int port) { this.port = port; }

    public int getBacklog() { return backlog; }
    public void setBacklog(int backlog) { this.backlog = backlog; }

    public boolean isAofEnabled() { return aofEnabled; }
    public void setAofEnabled(boolean aofEnabled) { this.aofEnabled = aofEnabled; }

    public String getAofFilePath() { return aofFilePath; }
    public void setAofFilePath(String aofFilePath) { this.aofFilePath = aofFilePath; }

    public boolean isRdbEnabled() { return rdbEnabled; }
    public void setRdbEnabled(boolean rdbEnabled) { this.rdbEnabled = rdbEnabled; }

    public String getRdbFilePath() { return rdbFilePath; }
    public void setRdbFilePath(String rdbFilePath) { this.rdbFilePath = rdbFilePath; }

    public int getExpiryDaemonIntervalSeconds() { return expiryDaemonIntervalSeconds; }
    public void setExpiryDaemonIntervalSeconds(int s) { this.expiryDaemonIntervalSeconds = s; }

    public boolean isAdminApiEnabled() { return adminApiEnabled; }
    public void setAdminApiEnabled(boolean adminApiEnabled) { this.adminApiEnabled = adminApiEnabled; }

    public int getAdminApiPort() { return adminApiPort; }
    public void setAdminApiPort(int adminApiPort) { this.adminApiPort = adminApiPort; }

    public String getMasterHost() { return masterHost; }
    public void setMasterHost(String masterHost) { this.masterHost = masterHost; }

    public int getMasterPort() { return masterPort; }
    public void setMasterPort(int masterPort) { this.masterPort = masterPort; }

    public int getTlsPort() { return tlsPort; }
    public void setTlsPort(int tlsPort) { this.tlsPort = tlsPort; }

    public String getTlsKeyStorePath() { return tlsKeyStorePath; }
    public void setTlsKeyStorePath(String tlsKeyStorePath) { this.tlsKeyStorePath = tlsKeyStorePath; }

    public String getTlsKeyStorePassword() { return tlsKeyStorePassword; }
    public void setTlsKeyStorePassword(String tlsKeyStorePassword) { this.tlsKeyStorePassword = tlsKeyStorePassword; }
}
