package com.parallel.datamigrator.progress;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class ProgressTracker {

    private static final Logger LOGGER = LoggerFactory.getLogger(ProgressTracker.class);

    private final Clock clock;

    public ProgressTracker() {
        this(Clock.systemUTC());
    }

    ProgressTracker(Clock clock) {
        this.clock = clock;
    }

    public TableProgress start(String tableName, long totalRows, int totalChunks) {
        LOGGER.info("Starting migration for table={} rows={} chunks={}", tableName, totalRows, totalChunks);
        return new TableProgress(tableName, totalRows, totalChunks, clock.instant());
    }

    public final class TableProgress {

        private final String tableName;
        private final long totalRows;
        private final int totalChunks;
        private final Instant startedAt;
        private final AtomicLong migratedRows = new AtomicLong();
        private final AtomicInteger completedChunks = new AtomicInteger();
        private final AtomicInteger failedChunks = new AtomicInteger();

        private TableProgress(String tableName, long totalRows, int totalChunks, Instant startedAt) {
            this.tableName = tableName;
            this.totalRows = totalRows;
            this.totalChunks = totalChunks;
            this.startedAt = startedAt;
        }

        public void recordSuccess(int chunkIndex, long rowsMigrated) {
            long currentRows = migratedRows.addAndGet(rowsMigrated);
            int currentChunks = completedChunks.incrementAndGet();
            MigrationProgress progress = snapshot();
            LOGGER.info(
                    "Chunk {} finished for table={} rows={} progress={}/{} ({}%) migratedRows={} elapsed={}",
                    chunkIndex,
                    tableName,
                    rowsMigrated,
                    currentChunks,
                    totalChunks,
                    String.format(Locale.ROOT, "%.2f", progress.percentComplete()),
                    currentRows,
                    progress.elapsed()
            );
        }

        public void recordFailure(int chunkIndex, Throwable throwable) {
            int currentFailures = failedChunks.incrementAndGet();
            LOGGER.warn(
                    "Chunk {} failed for table={} failures={} message={}",
                    chunkIndex,
                    tableName,
                    currentFailures,
                    throwable.getMessage()
            );
        }

        public MigrationProgress snapshot() {
            return new MigrationProgress(
                    tableName,
                    totalRows,
                    totalChunks,
                    migratedRows.get(),
                    completedChunks.get(),
                    failedChunks.get(),
                    Duration.between(startedAt, clock.instant())
            );
        }

        public void logCompletion() {
            MigrationProgress progress = snapshot();
            LOGGER.info(
                    "Completed migration for table={} chunks={}/{} rows={}/{} failures={} elapsed={}",
                    tableName,
                    progress.completedChunks(),
                    totalChunks,
                    progress.migratedRows(),
                    totalRows,
                    progress.failedChunks(),
                    progress.elapsed()
            );
        }
    }
}
