package com.parallel.datamigrator.scanner;

public record PrimaryKeyMetadata(
        String columnName,
        int jdbcType,
        String typeName
) {
}
