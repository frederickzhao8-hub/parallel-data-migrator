package com.parallel.datamigrator.scanner;

import java.util.List;

public interface TableScanner {

    List<TableMetadata> scanAllTables();

    TableMetadata scanTable(String tableName);
}
