# Radish Architecture & System Flow

```mermaid
graph TD
    %% Clients & Externals
    subgraph Clients["Clients & Network Layer"]
        CLI["redis-cli / SDKs"]
        CustomCLI["Radish Custom CLI"]
        WebBrowser["Web Dashboard (Port 6380)"]
        ReplicaNode["Follower Nodes (Port 6390)"]
    end

    %% Network & Server Layer
    subgraph ServerLayer["NIO Network & Event Loop Server"]
        Config["ConfigFileParser (radish.conf / TLS)"]
        Server["RadishServer (NIO Selector Event Loop)"]
        NioSession["NioSession (Stateful Non-Blocking Buffer & Protocol State)"]
        ConnectionMgr["ConnectionManager"]
        ActiveExpiry["ActiveExpiryDaemon (Probabilistic Sweeper)"]
    end

    %% Protocol Engine
    subgraph ProtocolLayer["RESP2 / RESP3 Protocol Engine"]
        RespParser["RespParser (Zero-Copy Frame Parser & ProtocolException Recovery)"]
        RespEncoder["RespEncoder (Dual-Mode RESP2 / RESP3 Types: %, ~, >, ,, #, _)"]
        HelloCmd["HelloCommand (Protocol Negotiation)"]
    end

    %% Routing & Dispatching
    subgraph ExecutionLayer["Command Dispatcher & Routing"]
        Dispatcher["CommandDispatcher (35+ Command Handlers)"]
    end

    %% Storage & Transactions
    subgraph StorageLayer["Storage & Transaction Engine"]
        StorageEngine["InMemoryStorage (ConcurrentHashMap)"]
        WatchMgr["WatchManager (Optimistic Key Locking)"]
        TxState["TransactionState (MULTI / EXEC / DISCARD)"]
        LRUEngine["Approximated LRU Eviction"]
    end

    %% Persistence Layer
    subgraph PersistenceLayer["Dual Persistence Engine"]
        AOF["AofWriter / AofLoader (everysec fsync & BGREWRITEAOF)"]
        RDB["RdbWriter / RdbLoader (SAVE / BGSAVE Binary Snapshots)"]
    end

    %% Replication Engine
    subgraph ReplicationLayer["Leader-Follower Replication Engine"]
        ReplMgr["ReplicationManager (Master / Replica Roles)"]
        Psync["PSYNC / RDB Full Resync Stream"]
        ReplStream["Real-Time Non-Blocking Write Stream"]
    end

    %% Admin & Monitoring
    subgraph AdminLayer["Embedded Admin API & Dashboard"]
        AdminHTTP["AdminHttpServer (JSON Endpoints /stats, /memory, /keys)"]
    end

    %% Interactions & Flows
    Config --> Server
    CLI -->|TCP Port 6379| Server
    CustomCLI -->|TCP Port 6379| Server
    WebBrowser -->|HTTP Port 6380| AdminHTTP
    ReplicaNode <-->|PSYNC / Command Stream| ReplMgr

    Server --> NioSession
    NioSession --> RespParser
    RespParser --> Dispatcher

    Dispatcher --> HelloCmd
    Dispatcher --> StorageEngine
    Dispatcher --> TxState
    TxState --> WatchMgr

    Dispatcher -->|Write-Through Mutating Ops| AOF
    Dispatcher -->|SAVE / BGSAVE| RDB
    Dispatcher -->|Broadcast Writes| ReplMgr

    ReplMgr --> Psync
    ReplMgr --> ReplStream
    Psync --> RDB

    ActiveExpiry --> StorageEngine
    LRUEngine --> StorageEngine
    AdminHTTP --> StorageEngine
    AdminHTTP --> ConnectionMgr
```
