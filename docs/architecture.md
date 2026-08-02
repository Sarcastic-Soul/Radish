# Radish Architecture & System Flow

```mermaid
graph TD
    %% Styling Definitions for Excalidraw & Mermaid
    classDef clientStyle fill:#dbeafe,stroke:#2563eb,stroke-width:2px,color:#1e40af;
    classDef serverStyle fill:#f3e8ff,stroke:#9333ea,stroke-width:2px,color:#6b21a8;
    classDef storageStyle fill:#ffe4e6,stroke:#e11d48,stroke-width:2px,color:#9f1239;
    classDef persistStyle fill:#d1fae5,stroke:#059669,stroke-width:2px,color:#065f46;

    %% 1. Clients
    subgraph Clients ["1. Clients & Connections"]
        CLI["redis-cli / Client Apps"]:::clientStyle
        CustomCLI["Radish Custom CLI"]:::clientStyle
        WebUI["Web Dashboard (Port 6380)"]:::clientStyle
    end

    %% 2. Server & RESP Engine
    subgraph Server ["2. NIO Event Loop & RESP Engine"]
        NioServer["RadishServer (NIO Selector Loop)"]:::serverStyle
        RespParser["RESP2 / RESP3 Protocol Parser"]:::serverStyle
        Dispatcher["Command Dispatcher (35+ Commands)"]:::serverStyle
    end

    %% 3. Storage & Concurrency
    subgraph Storage ["3. In-Memory Storage & Execution"]
        Memory["ConcurrentHashMap Storage"]:::storageStyle
        Transactions["Transactions & Optimistic Lock (MULTI / WATCH)"]:::storageStyle
        ExpiryDaemon["Probabilistic Active Expiry Sweeper"]:::storageStyle
    end

    %% 4. Persistence & Replication
    subgraph Persistence ["4. Persistence & Cluster Replication"]
        AOF["AofWriter (Write-Through Log & BGREWRITEAOF)"]:::persistStyle
        RDB["RdbWriter / RdbLoader (SAVE / BGSAVE dump.rdb)"]:::persistStyle
        Replication["ReplicationManager (Leader / Follower Stream)"]:::persistStyle
    end

    %% Simple Flow Connections
    CLI -->|TCP Port 6379| NioServer
    CustomCLI -->|TCP Port 6379| NioServer
    WebUI -->|HTTP Port 6380| Memory

    NioServer --> RespParser
    RespParser --> Dispatcher

    Dispatcher --> Memory
    Dispatcher --> Transactions
    Transactions --> Memory

    Dispatcher -->|Write Log| AOF
    Dispatcher -->|Binary Snapshot| RDB
    Dispatcher -->|Live Stream| Replication
    ExpiryDaemon -->|Sweeps Expired Keys| Memory
```
