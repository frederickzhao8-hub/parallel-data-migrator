package com.parallel.datamigrator.chunker;

public record ChunkRange(
        int index,
        Object startInclusive,
        Object endInclusive,
        int expectedRows
) {
}
