package com.parallel.datamigrator.worker;

public class ChunkMigrationException extends RuntimeException {

    public ChunkMigrationException(String message, Throwable cause) {
        super(message, cause);
    }
}
