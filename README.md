# Parallel Data Migrator

## Overview

Parallel Data Migrator is a Java 17 Spring Boot CLI for moving large datasets from MySQL to PostgreSQL with parallel, chunk-based workers. It exists to make bulk table migration more practical when single-threaded copy jobs become too slow for large tables.

The tool scans source metadata, splits eligible tables into primary key ranges, and migrates those ranges concurrently through JDBC. The current implementation is designed for MySQL to PostgreSQL migration workloads where target schemas already exist and data throughput matters more than schema transformation.

## Architecture

The migration flow is organized into a few focused components:

- `TableScanner` discovers source tables, columns, primary keys, row counts, and dependency order.
- `Chunker` splits a table into ordered primary key ranges sized for parallel execution.
- `MigrationOrchestrator` coordinates table migration, creates the worker pool, and joins chunk results.
- `ChunkWorker` reads one chunk from MySQL and batch-inserts it into PostgreSQL with retry handling.
- `ProgressTracker` emits chunk and table-level progress logs.
- `CLI` exposes the tool as a simple command-line interface.

```text
+-------------------+
| CLI               |
| migrate --all     |
| migrate --table X |
+---------+---------+
          |
          v
+------------------------+
| MigrationOrchestrator  |
+-----+-------------+----+
      |             |
      |             v
      |      +-------------+
      |      | TableScanner|
      |      +------+------+ 
      |             |
      |             v
      |      +-------------+
      |      |  Chunker    |
      |      +------+------+ 
      |             |
      v             v
+------------------------+
| Parallel ChunkWorkers  |
| read MySQL / write PG  |
+-----------+------------+
            |
            v
    +---------------+
    | ProgressTracker|
    +---------------+
```

## Features

- Parallel data migration for large tables
- Chunk-based table splitting using primary key ranges
- Retry handling for failed chunks
- Migration progress tracking in application logs
- CLI-based execution for single tables or full database runs
- Docker Compose test environment for local validation

## Project Structure

Core application code lives under `src/main/java/com/parallel/datamigrator`.

```text
src/main/java/com/parallel/datamigrator
├── chunker   # Primary key range chunk creation
├── cli       # Command-line parsing and execution
├── config    # Spring configuration and migration properties
├── progress  # Progress and status tracking
├── scanner   # Source table metadata discovery
└── worker    # Parallel migration orchestration and chunk execution
```

Supporting assets:

- `docker/mysql/init` contains sample MySQL schema and seed data.
- `docker/postgres/init` contains sample PostgreSQL target schema.
- `docker-compose.yml` starts the local MySQL/PostgreSQL test stack.

## Quick Start

### 1. Start the databases

```bash
docker compose up -d mysql postgres
```

### 2. Run a migration

Migrate all discovered tables:

```bash
mvn spring-boot:run -Dspring-boot.run.arguments="migrate --all"
```

For easier local testing of parallel chunk execution, lower the chunk size:

```bash
MIGRATION_CHUNK_SIZE=2 MIGRATION_WORKER_THREADS=3 \
mvn spring-boot:run -Dspring-boot.run.arguments="migrate --all"
```

### 3. Verify the data

Check the MySQL source:

```sql
SELECT COUNT(*) AS customers FROM customers;
SELECT COUNT(*) AS orders FROM orders;
```

Check the PostgreSQL target:

```sql
SELECT COUNT(*) AS customers FROM customers;
SELECT COUNT(*) AS orders FROM orders;
```

Or query both containers directly:

```bash
docker exec -it parallel-data-migrator-mysql \
  mysql -uroot -proot -D source_db \
  -e "SELECT COUNT(*) AS customers FROM customers; SELECT COUNT(*) AS orders FROM orders;"

docker exec -it parallel-data-migrator-postgres \
  psql -U postgres -d target_db \
  -c "SELECT COUNT(*) AS customers FROM customers; SELECT COUNT(*) AS orders FROM orders;"
```

## CLI Usage

Migrate all supported tables:

```bash
migrate --all
```

Migrate a single table:

```bash
migrate --table orders
```

Equivalent Maven invocations:

```bash
mvn spring-boot:run -Dspring-boot.run.arguments="migrate --all"
mvn spring-boot:run -Dspring-boot.run.arguments="migrate --table orders"
```

You can also run the packaged CLI through Docker Compose:

```bash
docker compose --profile tool run --rm migrator migrate --all
docker compose --profile tool run --rm migrator migrate --table customers
```

## Configuration

The application is configured through environment variables. The most important runtime controls are:

| Variable | Default | Description |
| --- | --- | --- |
| `MIGRATION_CHUNK_SIZE` | `10000` | Maximum rows per primary key range chunk |
| `MIGRATION_WORKER_THREADS` | `4` | Number of concurrent chunk workers |
| `MIGRATION_BATCH_SIZE` | `1000` | JDBC batch size for inserts |
| `MIGRATION_FETCH_SIZE` | `1000` | JDBC fetch size for source reads |
| `MIGRATION_RETRY_ATTEMPTS` | `3` | Retry attempts per failed chunk |
| `MIGRATION_RETRY_DELAY` | `PT2S` | Delay between retry attempts |
| `SOURCE_DB_URL` | `jdbc:mysql://localhost:3306/source_db?...` | MySQL source JDBC URL |
| `SOURCE_DB_USERNAME` | `root` | MySQL source username |
| `SOURCE_DB_PASSWORD` | `root` | MySQL source password |
| `TARGET_DB_URL` | `jdbc:postgresql://localhost:5432/target_db` | PostgreSQL target JDBC URL |
| `TARGET_DB_USERNAME` | `postgres` | PostgreSQL target username |
| `TARGET_DB_PASSWORD` | `postgres` | PostgreSQL target password |

Current operational assumptions:

- Source tables must have a single-column primary key.
- Target tables must already exist in PostgreSQL with compatible schemas.
- Migration is insert-only; it does not perform schema creation or upserts.

## Example Logs

```text
2026-03-16 19:13:24 INFO  Starting migration for table=orders rows=6 chunks=3
2026-03-16 19:13:24 INFO  Chunk 1 finished for table=orders rows=2 progress=1/3 (33.33%) migratedRows=2 elapsed=PT0.1S
2026-03-16 19:13:24 INFO  Chunk 2 finished for table=orders rows=2 progress=2/3 (66.67%) migratedRows=4 elapsed=PT0.2S
2026-03-16 19:13:25 INFO  Chunk 3 finished for table=orders rows=2 progress=3/3 (100.00%) migratedRows=6 elapsed=PT0.3S
2026-03-16 19:13:25 INFO  Completed migration for table=orders chunks=3/3 rows=6/6 failures=0 elapsed=PT0.3S
```

## Future Improvements

- Change data capture (CDC) replication for near-real-time sync
- Checkpoint recovery for resumable migrations
- Automatic schema diffing and target schema sync
- Metrics and observability integration with Prometheus/OpenTelemetry
- Dead-letter handling and persistent retry state for failed chunks

## Development

Run tests locally:

```bash
mvn test
```

Build the jar:

```bash
mvn package
```
