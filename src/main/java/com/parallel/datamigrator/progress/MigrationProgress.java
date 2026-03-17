package com.parallel.datamigrator.progress;

import java.time.Duration;

public record MigrationProgress(
        String tableName,
        long totalRows,
        int totalChunks,
        long migratedRows,
        int completedChunks,
        int failedChunks,
        Duration elapsed
) {

    public double percentComplete() {
        if (totalRows <= 0) {
            return completedChunks >= totalChunks ? 100.0 : 0.0;
        }
        return Math.min(100.0, (migratedRows * 100.0) / totalRows);
    }
}
