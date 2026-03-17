package com.parallel.datamigrator.scanner;

import java.util.List;

public record TableMetadata(
        String tableName,
        long rowCount,
        PrimaryKeyMetadata primaryKey,
        List<ColumnMetadata> columns
) {
}
