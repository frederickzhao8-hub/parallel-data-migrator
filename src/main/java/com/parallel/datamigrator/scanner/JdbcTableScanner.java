package com.parallel.datamigrator.scanner;

import com.parallel.datamigrator.common.SqlIdentifierQuoter;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class JdbcTableScanner implements TableScanner {

    private final DataSource sourceDataSource;
    private final JdbcTemplate sourceJdbcTemplate;

    public JdbcTableScanner(
            @Qualifier("sourceDataSource") DataSource sourceDataSource,
            @Qualifier("sourceJdbcTemplate") JdbcTemplate sourceJdbcTemplate
    ) {
        this.sourceDataSource = sourceDataSource;
        this.sourceJdbcTemplate = sourceJdbcTemplate;
    }

    @Override
    public List<TableMetadata> scanAllTables() {
        try (Connection connection = sourceDataSource.getConnection()) {
            List<String> tableNames = listTableNames(connection);
            List<String> orderedTableNames = orderByDependencies(connection, tableNames);
            List<TableMetadata> metadata = new ArrayList<>(orderedTableNames.size());
            for (String tableName : orderedTableNames) {
                metadata.add(scanTable(connection, tableName));
            }
            return metadata;
        } catch (SQLException exception) {
            throw new IllegalStateException("Failed to scan source tables", exception);
        }
    }

    @Override
    public TableMetadata scanTable(String tableName) {
        try (Connection connection = sourceDataSource.getConnection()) {
            String resolvedTableName = resolveTableName(connection, tableName);
            return scanTable(connection, resolvedTableName);
        } catch (SQLException exception) {
            throw new IllegalStateException("Failed to scan table " + tableName, exception);
        }
    }

    private TableMetadata scanTable(Connection connection, String resolvedTableName) throws SQLException {
        DatabaseMetaData metaData = connection.getMetaData();
        String catalog = connection.getCatalog();
        List<ColumnMetadata> columns = resolveColumns(metaData, catalog, resolvedTableName);
        PrimaryKeyMetadata primaryKey = resolvePrimaryKey(metaData, catalog, resolvedTableName, columns);
        long rowCount = countRows(resolvedTableName, metaData.getIdentifierQuoteString());
        return new TableMetadata(resolvedTableName, rowCount, primaryKey, columns);
    }

    private List<String> listTableNames(Connection connection) throws SQLException {
        DatabaseMetaData metaData = connection.getMetaData();
        String catalog = connection.getCatalog();
        List<String> tableNames = new ArrayList<>();
        try (ResultSet resultSet = metaData.getTables(catalog, null, "%", new String[]{"TABLE"})) {
            while (resultSet.next()) {
                tableNames.add(resultSet.getString("TABLE_NAME"));
            }
        }
        tableNames.sort(String::compareToIgnoreCase);
        return tableNames;
    }

    private String resolveTableName(Connection connection, String requestedTableName) throws SQLException {
        return listTableNames(connection).stream()
                .filter(table -> table.equalsIgnoreCase(requestedTableName))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Table not found in source database: " + requestedTableName));
    }

    private PrimaryKeyMetadata resolvePrimaryKey(
            DatabaseMetaData metaData,
            String catalog,
            String tableName,
            List<ColumnMetadata> columns
    ) throws SQLException {
        List<PrimaryKeyCandidate> primaryKeys = new ArrayList<>();
        try (ResultSet resultSet = metaData.getPrimaryKeys(catalog, null, tableName)) {
            while (resultSet.next()) {
                String columnName = resultSet.getString("COLUMN_NAME");
                short keySequence = resultSet.getShort("KEY_SEQ");
                primaryKeys.add(new PrimaryKeyCandidate(columnName, keySequence));
            }
        }

        primaryKeys.sort(Comparator.comparingInt(PrimaryKeyCandidate::sequence));
        if (primaryKeys.isEmpty()) {
            throw new IllegalStateException("Table " + tableName + " does not have a primary key");
        }
        if (primaryKeys.size() > 1) {
            throw new IllegalStateException("Table " + tableName + " uses a composite primary key, which is not supported");
        }

        String columnName = primaryKeys.get(0).columnName();
        Optional<ColumnMetadata> column = columns.stream()
                .filter(candidate -> candidate.name().equalsIgnoreCase(columnName))
                .findFirst();

        if (column.isEmpty()) {
            throw new IllegalStateException("Primary key column metadata missing for table " + tableName);
        }

        ColumnMetadata primaryKeyColumn = column.get();
        return new PrimaryKeyMetadata(primaryKeyColumn.name(), primaryKeyColumn.jdbcType(), primaryKeyColumn.typeName());
    }

    private List<ColumnMetadata> resolveColumns(DatabaseMetaData metaData, String catalog, String tableName) throws SQLException {
        List<ColumnMetadata> columns = new ArrayList<>();
        try (ResultSet resultSet = metaData.getColumns(catalog, null, tableName, "%")) {
            while (resultSet.next()) {
                columns.add(new ColumnMetadata(
                        resultSet.getString("COLUMN_NAME"),
                        resultSet.getInt("DATA_TYPE"),
                        resultSet.getString("TYPE_NAME"),
                        "YES".equalsIgnoreCase(resultSet.getString("IS_NULLABLE"))
                ));
            }
        }
        return columns;
    }

    private long countRows(String tableName, String quoteString) {
        String sql = "SELECT COUNT(*) FROM " + SqlIdentifierQuoter.quote(tableName, quoteString);
        Long rowCount = sourceJdbcTemplate.queryForObject(sql, Long.class);
        return rowCount == null ? 0L : rowCount;
    }

    private List<String> orderByDependencies(Connection connection, List<String> tableNames) throws SQLException {
        DatabaseMetaData metaData = connection.getMetaData();
        String catalog = connection.getCatalog();
        Set<String> knownTables = new HashSet<>(tableNames);
        Map<String, Set<String>> dependencies = new HashMap<>();
        Map<String, Set<String>> dependents = new HashMap<>();
        Map<String, Integer> incomingEdges = new HashMap<>();

        for (String tableName : tableNames) {
            dependencies.put(tableName, new HashSet<>());
            dependents.put(tableName, new HashSet<>());
            incomingEdges.put(tableName, 0);
        }

        for (String tableName : tableNames) {
            try (ResultSet resultSet = metaData.getImportedKeys(catalog, null, tableName)) {
                while (resultSet.next()) {
                    String parentTable = resultSet.getString("PKTABLE_NAME");
                    if (!knownTables.contains(parentTable) || parentTable.equalsIgnoreCase(tableName)) {
                        continue;
                    }
                    if (dependencies.get(tableName).add(parentTable)) {
                        dependents.get(parentTable).add(tableName);
                        incomingEdges.put(tableName, incomingEdges.get(tableName) + 1);
                    }
                }
            }
        }

        PriorityQueue<String> ready = new PriorityQueue<>(String::compareToIgnoreCase);
        for (Map.Entry<String, Integer> entry : incomingEdges.entrySet()) {
            if (entry.getValue() == 0) {
                ready.add(entry.getKey());
            }
        }

        List<String> ordered = new ArrayList<>(tableNames.size());
        while (!ready.isEmpty()) {
            String tableName = ready.poll();
            ordered.add(tableName);
            for (String dependent : dependents.get(tableName)) {
                int remaining = incomingEdges.computeIfPresent(dependent, (key, value) -> value - 1);
                if (remaining == 0) {
                    ready.add(dependent);
                }
            }
        }

        if (ordered.size() == tableNames.size()) {
            return ordered;
        }

        List<String> remaining = tableNames.stream()
                .filter(table -> !ordered.contains(table))
                .sorted(String::compareToIgnoreCase)
                .toList();
        ordered.addAll(remaining);
        return ordered;
    }

    private record PrimaryKeyCandidate(String columnName, short sequence) {
    }
}
