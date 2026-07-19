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
    
    private final ByteBuffer readBuffer = ByteBuffer.allocate(8192);
    private final ByteBuffer writeBuffer = ByteBuffer.allocate(8192 * 10);
    private final RespParser parser = new RespParser();

    public NioSession(SocketChannel channel, CommandDispatcher dispatcher, ConnectionManager connectionManager) {
        this.channel = channel;
        this.dispatcher = dispatcher;
        this.connectionManager = connectionManager;
    }

    public void read() throws IOException {
        int bytesRead = channel.read(readBuffer);
        if (bytesRead == -1) {
            throw new IOException("Client disconnected");
        }
        
        readBuffer.flip();
        
        while (readBuffer.hasRemaining()) {
            // Attempt to parse a complete command
            RespCommand command = parser.parse(readBuffer);
            if (command == null) {
                // Incomplete command, break and wait for more data
                break;
            }
            
            // We have a complete command! Execute it.
            Object result = handleCommand(command);
            if (result != null) {
                byte[] encoded = RespEncoder.encode(result);
                // Append to write buffer (expand if needed, but for now assume it fits)
                if (writeBuffer.remaining() < encoded.length) {
                    // Simple flush mechanism or buffer expansion could go here in production
                    // For now, if we run out of space, we could compact/expand.
                    // Let's just clear it if it's full for simplicity, or we should handle it properly.
                }
                writeBuffer.put(encoded);
            }
        }
        
        // Compact buffer for next read
        readBuffer.compact();
    }

    public void write() throws IOException {
        writeBuffer.flip();
        if (writeBuffer.hasRemaining()) {
            channel.write(writeBuffer);
        }
        writeBuffer.compact();
    }

    public boolean hasDataToWrite() {
        return writeBuffer.position() > 0;
    }

    private Object handleCommand(RespCommand command) {
        String cmd = command.getCommand();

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
            return RespSimpleString.OK;
        }

        if (cmd.equals("EXEC")) {
            if (!txState.isInTransaction()) {
                return com.radish.protocol.RespError.err("ERR EXEC without MULTI");
            }
            List<RespCommand> queued = txState.flushQueue();
            List<Object> results = new ArrayList<>();
            for (RespCommand qCmd : queued) {
                results.add(dispatcher.dispatch(qCmd));
            }
            return results; 
        }

        if (txState.isInTransaction()) {
            txState.enqueue(command);
            return new RespSimpleString("QUEUED");
        }

        return dispatcher.dispatch(command);
    }

    public void close() {
        try {
            if (channel.isOpen()) channel.close();
        } catch (IOException e) {
            // Ignore
        }
    }
}
