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

    // Active expiry
    private int expiryDaemonIntervalSeconds = 10;

    // HTTP admin API
    private boolean adminApiEnabled = true;
    private int adminApiPort = 6380;

    // LRU Eviction
    private int maxKeys = -1; // -1 means no limit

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

    public int getExpiryDaemonIntervalSeconds() { return expiryDaemonIntervalSeconds; }
    public void setExpiryDaemonIntervalSeconds(int s) { this.expiryDaemonIntervalSeconds = s; }

    public boolean isAdminApiEnabled() { return adminApiEnabled; }
    public void setAdminApiEnabled(boolean adminApiEnabled) { this.adminApiEnabled = adminApiEnabled; }

    public int getAdminApiPort() { return adminApiPort; }
    public void setAdminApiPort(int adminApiPort) { this.adminApiPort = adminApiPort; }
}
