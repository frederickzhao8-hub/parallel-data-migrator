package com.parallel.datamigrator.worker;

public record ChunkMigrationResult(
        int chunkIndex,
        long rowsMigrated,
        int attempts
) {
}
