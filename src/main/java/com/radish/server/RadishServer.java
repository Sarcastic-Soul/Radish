package com.radish.server;

import com.radish.command.CommandDispatcher;
import com.radish.config.ServerConfig;
import com.radish.http.AdminHttpServer;
import com.radish.persistence.AofLoader;
import com.radish.persistence.AofWriter;
import com.radish.persistence.RdbLoader;
import com.radish.pubsub.PubSubManager;
import com.radish.replication.ReplicationManager;
import com.radish.storage.InMemoryStorage;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.util.Iterator;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * NIO-based event loop server that listens on the configured port.
 *
 * <p>Initializes and wires together:
 * <ul>
 *   <li>AOF persistence</li>
 *   <li>Active expiry daemon</li>
 *   <li>HTTP Admin API</li>
 *   <li>Pub/Sub manager</li>
 * </ul>
 */
public class RadishServer {

    private final ServerConfig config;
    private final InMemoryStorage storage;
    private final PubSubManager pubSubManager;
    private final ReplicationManager replicationManager;
    private CommandDispatcher dispatcher;
    private final ConnectionManager connectionManager;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private Selector selector;
    private ServerSocketChannel serverSocketChannel;
    private AofWriter aofWriter;
    private ActiveExpiryDaemon expiryDaemon;
    private AdminHttpServer adminHttpServer;

    public RadishServer(ServerConfig config) {
        this.config = config;
        this.storage = new InMemoryStorage(config.getMaxKeys());
        this.pubSubManager = new PubSubManager();
        this.connectionManager = new ConnectionManager();
        this.replicationManager = new ReplicationManager();
        this.storage.setReplicationManager(replicationManager);
    }

    public void start() {
        if (config.isRdbEnabled()) {
            RdbLoader rdbLoader = new RdbLoader(config.getRdbFilePath(), storage);
            rdbLoader.load();
        }

        this.dispatcher = new CommandDispatcher(storage, pubSubManager, null, config.getRdbFilePath(), replicationManager, config.getPort());

        if (config.getMasterHost() != null && config.getMasterPort() > 0) {
            replicationManager.connectToMaster(config.getMasterHost(), config.getMasterPort(), config.getPort(), storage, dispatcher);
        }

        if (config.isAofEnabled()) {
            AofLoader loader = new AofLoader(config.getAofFilePath(), dispatcher);
            loader.load();

            try {
                this.aofWriter = new AofWriter(config.getAofFilePath());
                dispatcher.setAofWriter(aofWriter);
                System.out.println("[AOF] Write-through enabled. File: " + config.getAofFilePath());
            } catch (IOException e) {
                System.err.println("[AOF] Failed to open AOF file: " + e.getMessage());
            }
        }

        expiryDaemon = new ActiveExpiryDaemon(storage, config.getExpiryDaemonIntervalSeconds());
        expiryDaemon.start();

        if (config.isAdminApiEnabled()) {
            adminHttpServer = new AdminHttpServer(config.getAdminApiPort(), storage, connectionManager);
            adminHttpServer.start();
        }

        try {
            selector = Selector.open();
            serverSocketChannel = ServerSocketChannel.open();
            serverSocketChannel.bind(new InetSocketAddress(config.getPort()));
            serverSocketChannel.configureBlocking(false);
            serverSocketChannel.register(selector, SelectionKey.OP_ACCEPT);

            running.set(true);
            System.out.println("Radish (NIO) started on port " + config.getPort());
            System.out.println("Ready to accept non-blocking connections.");

            while (running.get()) {
                selector.select();
                Iterator<SelectionKey> iter = selector.selectedKeys().iterator();

                while (iter.hasNext()) {
                    SelectionKey key = iter.next();
                    iter.remove();

                    if (!key.isValid()) continue;

                    if (key.isAcceptable()) {
                        accept(key);
                    } else if (key.isReadable()) {
                        read(key);
                    } else if (key.isWritable()) {
                        write(key);
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("NIO Server error: " + e.getMessage());
        }
    }

    private void accept(SelectionKey key) throws IOException {
        ServerSocketChannel serverChannel = (ServerSocketChannel) key.channel();
        SocketChannel socketChannel = serverChannel.accept();
        socketChannel.configureBlocking(false);
        NioSession session = new NioSession(socketChannel, dispatcher, connectionManager);
        connectionManager.add(session);
        socketChannel.register(selector, SelectionKey.OP_READ, session);
    }

    private void read(SelectionKey key) {
        NioSession session = (NioSession) key.attachment();
        try {
            session.read();
            if (session.hasDataToWrite()) {
                key.interestOps(SelectionKey.OP_READ | SelectionKey.OP_WRITE);
            }
        } catch (IOException e) {
            session.close();
            key.cancel();
            connectionManager.remove(session);
        }
    }

    private void write(SelectionKey key) {
        NioSession session = (NioSession) key.attachment();
        try {
            session.write();
            if (!session.hasDataToWrite()) {
                key.interestOps(SelectionKey.OP_READ);
            }
        } catch (IOException e) {
            session.close();
            key.cancel();
            connectionManager.remove(session);
        }
    }

    public void stop() {
        running.set(false);
        if (selector != null) selector.wakeup(); // break out of select()
        connectionManager.closeAll();

        if (expiryDaemon != null) expiryDaemon.stop();
        if (adminHttpServer != null) adminHttpServer.stop();

        if (aofWriter != null) {
            try { aofWriter.close(); } catch (IOException e) { /* ignore */ }
        }

        try {
            if (serverSocketChannel != null && serverSocketChannel.isOpen()) serverSocketChannel.close();
            if (selector != null && selector.isOpen()) selector.close();
        } catch (IOException e) {
            System.err.println("Error closing NIO selector: " + e.getMessage());
        }

        System.out.println("Radish server stopped.");
    }
}
