package com.radish.persistence;

import com.radish.command.CommandDispatcher;
import com.radish.protocol.RespCommand;
import com.radish.protocol.RespParser;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;

/**
 * Replays an Append-Only File (AOF) on server startup to restore state.
 */
public class AofLoader {

    private final String filePath;
    private final CommandDispatcher dispatcher;

    public AofLoader(String filePath, CommandDispatcher dispatcher) {
        this.filePath = filePath;
        this.dispatcher = dispatcher;
    }

    public int load() {
        File file = new File(filePath);
        if (!file.exists()) {
            System.out.println("[AOF] No existing AOF file found at: " + filePath);
            return 0;
        }

        int count = 0;
        System.out.println("[AOF] Replaying from: " + filePath);

        try (RandomAccessFile raf = new RandomAccessFile(file, "r");
             FileChannel channel = raf.getChannel()) {
             
            if (channel.size() > 0) {
                MappedByteBuffer buffer = channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size());
                RespParser parser = new RespParser();
                
                while (buffer.hasRemaining()) {
                    RespCommand command;
                    try {
                        command = parser.parse(buffer);
                    } catch (com.radish.protocol.ProtocolException pe) {
                        System.err.println("[AOF] Malformed AOF frame encountered: " + pe.getMessage());
                        break;
                    }
                    if (command == null) break;
                    dispatcher.dispatch(command);
                    count++;
                }
            }
        } catch (IOException e) {
            System.err.println("[AOF] Error during replay: " + e.getMessage());
        }

        System.out.println("[AOF] Replay complete. " + count + " commands loaded.");
        return count;
    }
}
