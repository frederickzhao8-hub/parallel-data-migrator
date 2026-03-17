package com.parallel.datamigrator.scanner;

public record ColumnMetadata(
        String name,
        int jdbcType,
        String typeName,
        boolean nullable
) {
}
