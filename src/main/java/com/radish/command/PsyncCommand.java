package com.radish.command;

import com.radish.persistence.RdbWriter;
import com.radish.protocol.RespRawPayload;
import com.radish.replication.ReplicationManager;
import com.radish.storage.InMemoryStorage;
import com.radish.storage.StorageEngine;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Handles PSYNC and SYNC commands.
 * Returns +FULLRESYNC <run_id> 0\r\n$<length>\r\n<rdb_bytes>
 */
public class PsyncCommand implements CommandHandler {

    private final ReplicationManager replicationManager;
    private final StorageEngine storage;
    private final String rdbFilePath;

    public PsyncCommand(ReplicationManager replicationManager, StorageEngine storage, String rdbFilePath) {
        this.replicationManager = replicationManager;
        this.storage = storage;
        this.rdbFilePath = rdbFilePath;
    }

    @Override
    public Object execute(List<String> args) {
        if (storage instanceof InMemoryStorage ims) {
            String syncRdbPath = "sync_" + rdbFilePath;
            RdbWriter.save(syncRdbPath, ims);

            File file = new File(syncRdbPath);
            byte[] rdbBytes = new byte[(int) file.length()];
            try (FileInputStream fis = new FileInputStream(file)) {
                fis.read(rdbBytes);
            } catch (Exception e) {
                return com.radish.protocol.RespError.err("ERR failed to read RDB snapshot for full resync");
            } finally {
                file.delete();
            }

            try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                String header = "+FULLRESYNC " + replicationManager.getMasterRunId() + " 0\r\n$" + rdbBytes.length + "\r\n";
                baos.write(header.getBytes(StandardCharsets.UTF_8));
                baos.write(rdbBytes);
                return new RespRawPayload(baos.toByteArray());
            } catch (Exception e) {
                return com.radish.protocol.RespError.err("ERR full resync encoding error");
            }
        }
        return com.radish.protocol.RespError.err("ERR storage engine does not support RDB snapshotting");
    }
}
