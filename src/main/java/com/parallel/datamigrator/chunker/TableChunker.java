package com.parallel.datamigrator.chunker;

import com.parallel.datamigrator.scanner.TableMetadata;
import java.util.List;

public interface TableChunker {

    List<ChunkRange> createChunks(TableMetadata tableMetadata);
}
