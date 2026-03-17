package com.parallel.datamigrator.chunker;

import com.parallel.datamigrator.common.SqlIdentifierQuoter;
import com.parallel.datamigrator.config.MigrationProperties;
import com.parallel.datamigrator.scanner.PrimaryKeyMetadata;
import com.parallel.datamigrator.scanner.TableMetadata;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Component
public class JdbcTableChunker implements TableChunker {

    private final DataSource sourceDataSource;
    private final MigrationProperties migrationProperties;

    public JdbcTableChunker(
            @Qualifier("sourceDataSource") DataSource sourceDataSource,
            MigrationProperties migrationProperties
    ) {
        this.sourceDataSource = sourceDataSource;
        this.migrationProperties = migrationProperties;
    }

    @Override
    public List<ChunkRange> createChunks(TableMetadata tableMetadata) {
        if (tableMetadata.rowCount() == 0) {
            return List.of();
        }

        try (Connection connection = sourceDataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            String tableName = SqlIdentifierQuoter.quote(tableMetadata.tableName(), metaData.getIdentifierQuoteString());
            PrimaryKeyMetadata primaryKey = tableMetadata.primaryKey();
            String primaryKeyColumn = SqlIdentifierQuoter.quote(primaryKey.columnName(), metaData.getIdentifierQuoteString());
            int chunkSize = migrationProperties.getChunkSize();

            List<ChunkRange> chunks = new ArrayList<>();
            Object cursor = null;
            int chunkIndex = 1;

            while (true) {
                String sql = cursor == null
                        ? "SELECT " + primaryKeyColumn + " FROM " + tableName
                        + " ORDER BY " + primaryKeyColumn + " LIMIT ?"
                        : "SELECT " + primaryKeyColumn + " FROM " + tableName
                        + " WHERE " + primaryKeyColumn + " > ?"
                        + " ORDER BY " + primaryKeyColumn + " LIMIT ?";

                List<Object> keys = fetchChunkBoundaries(connection, sql, cursor, chunkSize);
                if (keys.isEmpty()) {
                    break;
                }

                chunks.add(new ChunkRange(
                        chunkIndex++,
                        keys.get(0),
                        keys.get(keys.size() - 1),
                        keys.size()
                ));
                cursor = keys.get(keys.size() - 1);
                if (keys.size() < chunkSize) {
                    break;
                }
            }

            return chunks;
        } catch (SQLException exception) {
            throw new IllegalStateException("Failed to create chunks for table " + tableMetadata.tableName(), exception);
        }
    }

    private List<Object> fetchChunkBoundaries(Connection connection, String sql, Object cursor, int chunkSize) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            int parameterIndex = 1;
            if (cursor != null) {
                statement.setObject(parameterIndex++, cursor);
            }
            statement.setInt(parameterIndex, chunkSize);
            statement.setFetchSize(chunkSize);

            List<Object> keys = new ArrayList<>();
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    keys.add(resultSet.getObject(1));
                }
            }
            return keys;
        }
    }
}
