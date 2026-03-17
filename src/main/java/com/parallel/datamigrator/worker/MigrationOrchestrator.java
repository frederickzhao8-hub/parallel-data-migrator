package com.parallel.datamigrator.worker;

import com.parallel.datamigrator.chunker.ChunkRange;
import com.parallel.datamigrator.chunker.TableChunker;
import com.parallel.datamigrator.config.MigrationProperties;
import com.parallel.datamigrator.progress.ProgressTracker;
import com.parallel.datamigrator.progress.ProgressTracker.TableProgress;
import com.parallel.datamigrator.scanner.TableMetadata;
import com.parallel.datamigrator.scanner.TableScanner;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class MigrationOrchestrator {

    private static final Logger LOGGER = LoggerFactory.getLogger(MigrationOrchestrator.class);

    private final TableScanner tableScanner;
    private final TableChunker tableChunker;
    private final ChunkWorker chunkWorker;
    private final ProgressTracker progressTracker;
    private final MigrationProperties migrationProperties;

    public MigrationOrchestrator(
            TableScanner tableScanner,
            TableChunker tableChunker,
            ChunkWorker chunkWorker,
            ProgressTracker progressTracker,
            MigrationProperties migrationProperties
    ) {
        this.tableScanner = tableScanner;
        this.tableChunker = tableChunker;
        this.chunkWorker = chunkWorker;
        this.progressTracker = progressTracker;
        this.migrationProperties = migrationProperties;
    }

    public void migrateTable(String tableName) {
        TableMetadata tableMetadata = tableScanner.scanTable(tableName);
        migrateTable(tableMetadata);
    }

    public void migrateAll() {
        List<TableMetadata> tables = tableScanner.scanAllTables();
        LOGGER.info("Discovered {} source tables", tables.size());
        for (TableMetadata tableMetadata : tables) {
            migrateTable(tableMetadata);
        }
    }

    private void migrateTable(TableMetadata tableMetadata) {
        LOGGER.info(
                "Table scan complete table={} rows={} primaryKey={}",
                tableMetadata.tableName(),
                tableMetadata.rowCount(),
                tableMetadata.primaryKey().columnName()
        );

        List<ChunkRange> chunks = tableChunker.createChunks(tableMetadata);
        TableProgress tableProgress = progressTracker.start(
                tableMetadata.tableName(),
                tableMetadata.rowCount(),
                chunks.size()
        );

        if (chunks.isEmpty()) {
            tableProgress.logCompletion();
            return;
        }

        ExecutorService executorService = Executors.newFixedThreadPool(migrationProperties.getWorkerThreads());
        List<CompletableFuture<ChunkMigrationResult>> futures = new ArrayList<>(chunks.size());

        try {
            for (ChunkRange chunk : chunks) {
                futures.add(CompletableFuture.supplyAsync(() -> chunkWorker.migrateChunk(tableMetadata, chunk), executorService)
                        .whenComplete((result, throwable) -> {
                            if (throwable == null && result != null) {
                                tableProgress.recordSuccess(result.chunkIndex(), result.rowsMigrated());
                            } else {
                                tableProgress.recordFailure(chunk.index(), unwrap(throwable));
                            }
                        }));
            }

            List<Throwable> failures = new ArrayList<>();
            for (CompletableFuture<ChunkMigrationResult> future : futures) {
                try {
                    future.join();
                } catch (CompletionException exception) {
                    failures.add(unwrap(exception));
                }
            }

            if (!failures.isEmpty()) {
                throw new IllegalStateException(
                        "Migration failed for table " + tableMetadata.tableName() + " with " + failures.size() + " chunk errors",
                        failures.get(0)
                );
            }

            tableProgress.logCompletion();
        } finally {
            shutdown(executorService);
        }
    }

    private Throwable unwrap(Throwable throwable) {
        if (throwable instanceof CompletionException completionException && completionException.getCause() != null) {
            return completionException.getCause();
        }
        return throwable;
    }

    private void shutdown(ExecutorService executorService) {
        executorService.shutdown();
        try {
            if (!executorService.awaitTermination(10, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
        } catch (InterruptedException interruptedException) {
            executorService.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
