package com.parallel.datamigrator.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class ProgressTrackerTest {

    @Test
    void tracksChunkCompletion() {
        ProgressTracker tracker = new ProgressTracker(Clock.fixed(Instant.parse("2026-03-16T10:15:30Z"), ZoneOffset.UTC));
        ProgressTracker.TableProgress progress = tracker.start("orders", 100, 2);

        progress.recordSuccess(1, 40);
        progress.recordSuccess(2, 60);

        MigrationProgress snapshot = progress.snapshot();
        assertEquals(100, snapshot.migratedRows());
        assertEquals(2, snapshot.completedChunks());
        assertEquals(0, snapshot.failedChunks());
        assertEquals(100.0, snapshot.percentComplete());
    }
}
