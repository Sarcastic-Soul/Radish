package com.radish.server;

import com.radish.command.CommandDispatcher;
import com.radish.protocol.RespCommand;
import com.radish.protocol.RespEncoder;
import com.radish.protocol.RespParser;
import com.radish.protocol.RespSimpleString;
import com.radish.transaction.TransactionState;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.util.ArrayList;
import java.util.List;

/**
 * Handles a single client connection in a non-blocking way.
 */
public class NioSession {
    private final SocketChannel channel;
    private final CommandDispatcher dispatcher;
    private final ConnectionManager connectionManager;
    private final TransactionState txState = new TransactionState();
    private int protocolVersion = 2;
    
    private ByteBuffer readBuffer = ByteBuffer.allocate(65536);
    private ByteBuffer writeBuffer = ByteBuffer.allocate(65536);
    private final RespParser parser = new RespParser();

    public NioSession(SocketChannel channel, CommandDispatcher dispatcher, ConnectionManager connectionManager) {
        this.channel = channel;
        this.dispatcher = dispatcher;
        this.connectionManager = connectionManager;
    }

    public int getProtocolVersion() {
        return protocolVersion;
    }

    public void setProtocolVersion(int protocolVersion) {
        this.protocolVersion = protocolVersion;
    }

    public void read() throws IOException {
        readBuffer = ensureReadCapacity(readBuffer);
        int bytesRead = channel.read(readBuffer);
        if (bytesRead == -1) {
            throw new IOException("Client disconnected");
        }

        readBuffer.flip();

        while (readBuffer.hasRemaining()) {
            int startPos = readBuffer.position();
            RespCommand command;
            try {
                command = parser.parse(readBuffer);
            } catch (com.radish.protocol.ProtocolException pe) {
                byte[] errBytes = RespEncoder.encode(com.radish.protocol.RespError.err(pe.getMessage()), protocolVersion);
                writeBuffer = ensureWriteCapacity(writeBuffer, errBytes.length);
                writeBuffer.put(errBytes);
                readBuffer.clear();
                break;
            }

            if (command == null) {
                readBuffer.position(startPos);
                break;
            }

            // A null result is a reply too: it is encoded as nil
            Object result = handleCommand(command);
            byte[] encoded = RespEncoder.encode(result, protocolVersion);
            writeBuffer = ensureWriteCapacity(writeBuffer, encoded.length);
            writeBuffer.put(encoded);
        }

        if (readBuffer.hasRemaining()) {
            readBuffer.compact();
        } else {
            readBuffer.clear();
        }
    }

    private ByteBuffer ensureReadCapacity(ByteBuffer buffer) {
        if (!buffer.hasRemaining()) {
            ByteBuffer newBuffer = ByteBuffer.allocate(buffer.capacity() * 2);
            buffer.flip();
            newBuffer.put(buffer);
            return newBuffer;
        }
        return buffer;
    }

    private ByteBuffer ensureWriteCapacity(ByteBuffer buffer, int needed) {
        if (buffer.remaining() < needed) {
            int newCapacity = Math.max(buffer.capacity() * 2, buffer.position() + needed + 4096);
            ByteBuffer newBuffer = ByteBuffer.allocate(newCapacity);
            buffer.flip();
            newBuffer.put(buffer);
            return newBuffer;
        }
        return buffer;
    }

    public boolean write() throws IOException {
        writeBuffer.flip();
        if (writeBuffer.hasRemaining()) {
            channel.write(writeBuffer);
        }
        boolean remainingData = writeBuffer.hasRemaining();
        writeBuffer.compact();
        return remainingData;
    }

    public boolean hasDataToWrite() {
        return writeBuffer.position() > 0;
    }

    private Object handleCommand(RespCommand command) {
        String cmd = command.getCommand();

        if (cmd.equals("HELLO")) {
            com.radish.command.CommandHandler h = dispatcher.getHandler("HELLO");
            if (h instanceof com.radish.command.HelloCommand helloCmd) {
                helloCmd.setActiveSession(this);
            }
        }

        if (cmd.equals("WATCH")) {
            if (txState.isInTransaction()) {
                return com.radish.protocol.RespError.err("ERR WATCH inside MULTI is not allowed");
            }
            if (command.getArguments().isEmpty()) {
                return com.radish.protocol.RespError.wrongNumberOfArguments("WATCH");
            }
            dispatcher.getWatchManager().watch(txState, command.getArguments());
            return RespSimpleString.OK;
        }

        if (cmd.equals("UNWATCH")) {
            dispatcher.getWatchManager().unwatch(txState);
            return RespSimpleString.OK;
        }

        if (cmd.equals("MULTI")) {
            if (txState.isInTransaction()) {
                return com.radish.protocol.RespError.err("ERR MULTI calls can not be nested");
            }
            txState.begin();
            return RespSimpleString.OK;
        }

        if (cmd.equals("DISCARD")) {
            if (!txState.isInTransaction()) {
                return com.radish.protocol.RespError.err("ERR DISCARD without MULTI");
            }
            txState.discard();
            dispatcher.getWatchManager().unwatch(txState);
            return RespSimpleString.OK;
        }

        if (cmd.equals("EXEC")) {
            if (!txState.isInTransaction()) {
                return com.radish.protocol.RespError.err("ERR EXEC without MULTI");
            }
            boolean dirty = txState.isDirty();
            List<RespCommand> queued = txState.flushQueue();
            dispatcher.getWatchManager().unwatch(txState);

            if (dirty) {
                return null;
            }

            List<Object> results = new ArrayList<>();
            for (RespCommand qCmd : queued) {
                results.add(dispatcher.dispatch(qCmd));
            }
            return results; 
        }

        if (cmd.equals("PSYNC") || cmd.equals("SYNC")) {
            dispatcher.getReplicationManager().registerReplica(channel);
        }

        if (txState.isInTransaction()) {
            txState.enqueue(command);
            return new RespSimpleString("QUEUED");
        }

        return dispatcher.dispatch(command);
    }

    public void close() {
        if (dispatcher != null) {
            if (dispatcher.getWatchManager() != null) {
                dispatcher.getWatchManager().unwatch(txState);
            }
            if (dispatcher.getReplicationManager() != null) {
                dispatcher.getReplicationManager().unregisterReplica(channel);
            }
        }
        try {
            if (channel.isOpen()) channel.close();
        } catch (IOException e) {
            // Ignore
        }
    }
}
