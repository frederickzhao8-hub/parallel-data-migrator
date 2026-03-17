package com.parallel.datamigrator.worker;

import com.parallel.datamigrator.chunker.ChunkRange;
import com.parallel.datamigrator.common.SqlIdentifierQuoter;
import com.parallel.datamigrator.config.MigrationProperties;
import com.parallel.datamigrator.scanner.ColumnMetadata;
import com.parallel.datamigrator.scanner.PrimaryKeyMetadata;
import com.parallel.datamigrator.scanner.TableMetadata;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Component
public class ChunkWorker {

    private static final Logger LOGGER = LoggerFactory.getLogger(ChunkWorker.class);

    private final DataSource sourceDataSource;
    private final DataSource targetDataSource;
    private final MigrationProperties properties;

    public ChunkWorker(
            @Qualifier("sourceDataSource") DataSource sourceDataSource,
            @Qualifier("targetDataSource") DataSource targetDataSource,
            MigrationProperties properties
    ) {
        this.sourceDataSource = sourceDataSource;
        this.targetDataSource = targetDataSource;
        this.properties = properties;
    }

    public ChunkMigrationResult migrateChunk(TableMetadata tableMetadata, ChunkRange chunkRange) {
        Exception lastFailure = null;
        for (int attempt = 1; attempt <= properties.getRetryAttempts(); attempt++) {
            try {
                long migratedRows = copyChunk(tableMetadata, chunkRange);
                return new ChunkMigrationResult(chunkRange.index(), migratedRows, attempt);
            } catch (Exception exception) {
                lastFailure = exception;
                LOGGER.warn(
                        "Chunk {} for table={} failed on attempt {}/{}",
                        chunkRange.index(),
                        tableMetadata.tableName(),
                        attempt,
                        properties.getRetryAttempts(),
                        exception
                );
                if (attempt < properties.getRetryAttempts()) {
                    sleep(properties.getRetryDelay());
                }
            }
        }
        throw new ChunkMigrationException(
                "Chunk " + chunkRange.index() + " failed for table " + tableMetadata.tableName(),
                lastFailure
        );
    }

    private long copyChunk(TableMetadata tableMetadata, ChunkRange chunkRange) throws SQLException {
        try (Connection sourceConnection = sourceDataSource.getConnection();
             Connection targetConnection = targetDataSource.getConnection()) {

            sourceConnection.setReadOnly(true);
            sourceConnection.setAutoCommit(false);
            targetConnection.setAutoCommit(false);

            DatabaseMetaData sourceMeta = sourceConnection.getMetaData();
            DatabaseMetaData targetMeta = targetConnection.getMetaData();
            String selectSql = buildSelectSql(tableMetadata, sourceMeta.getIdentifierQuoteString());
            String insertSql = buildInsertSql(tableMetadata, targetMeta.getIdentifierQuoteString());

            try (PreparedStatement selectStatement = sourceConnection.prepareStatement(
                    selectSql,
                    ResultSet.TYPE_FORWARD_ONLY,
                    ResultSet.CONCUR_READ_ONLY
            );
                 PreparedStatement insertStatement = targetConnection.prepareStatement(insertSql)) {

                configureSelectStatement(selectStatement, tableMetadata.primaryKey(), chunkRange);
                selectStatement.setFetchSize(properties.getFetchSize());

                long migratedRows = streamRows(tableMetadata.columns(), selectStatement, insertStatement);
                targetConnection.commit();
                return migratedRows;
            } catch (SQLException exception) {
                targetConnection.rollback();
                throw exception;
            }
        }
    }

    private String buildSelectSql(TableMetadata tableMetadata, String quoteString) {
        String tableName = SqlIdentifierQuoter.quote(tableMetadata.tableName(), quoteString);
        String columnList = tableMetadata.columns().stream()
                .map(ColumnMetadata::name)
                .map(column -> SqlIdentifierQuoter.quote(column, quoteString))
                .reduce((left, right) -> left + ", " + right)
                .orElseThrow();
        String primaryKey = SqlIdentifierQuoter.quote(tableMetadata.primaryKey().columnName(), quoteString);
        return "SELECT " + columnList
                + " FROM " + tableName
                + " WHERE " + primaryKey + " >= ? AND " + primaryKey + " <= ?"
                + " ORDER BY " + primaryKey;
    }

    private String buildInsertSql(TableMetadata tableMetadata, String quoteString) {
        String tableName = SqlIdentifierQuoter.quote(tableMetadata.tableName(), quoteString);
        String columns = tableMetadata.columns().stream()
                .map(ColumnMetadata::name)
                .map(column -> SqlIdentifierQuoter.quote(column, quoteString))
                .reduce((left, right) -> left + ", " + right)
                .orElseThrow();
        String placeholders = tableMetadata.columns().stream()
                .map(column -> "?")
                .reduce((left, right) -> left + ", " + right)
                .orElseThrow();

        return "INSERT INTO " + tableName + " (" + columns + ") VALUES (" + placeholders + ")";
    }

    private void configureSelectStatement(
            PreparedStatement selectStatement,
            PrimaryKeyMetadata primaryKeyMetadata,
            ChunkRange chunkRange
    ) throws SQLException {
        selectStatement.setObject(1, chunkRange.startInclusive(), primaryKeyMetadata.jdbcType());
        selectStatement.setObject(2, chunkRange.endInclusive(), primaryKeyMetadata.jdbcType());
    }

    private long streamRows(
            List<ColumnMetadata> columns,
            PreparedStatement selectStatement,
            PreparedStatement insertStatement
    ) throws SQLException {
        try (ResultSet resultSet = selectStatement.executeQuery()) {
            long rowsMigrated = 0;
            int batchedStatements = 0;

            while (resultSet.next()) {
                for (int columnIndex = 0; columnIndex < columns.size(); columnIndex++) {
                    insertStatement.setObject(columnIndex + 1, resultSet.getObject(columnIndex + 1));
                }
                insertStatement.addBatch();
                batchedStatements++;
                rowsMigrated++;

                if (batchedStatements >= properties.getBatchSize()) {
                    insertStatement.executeBatch();
                    batchedStatements = 0;
                }
            }

            if (batchedStatements > 0) {
                insertStatement.executeBatch();
            }

            return rowsMigrated;
        }
    }

    private void sleep(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Chunk retry delay interrupted", interruptedException);
        }
    }
}
