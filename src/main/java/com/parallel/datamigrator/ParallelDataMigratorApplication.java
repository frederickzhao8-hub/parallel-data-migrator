package com.parallel.datamigrator;

import com.parallel.datamigrator.config.MigrationProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Entry point for the parallel-data-migrator CLI.
 *
 * <p>This project demonstrates parallel data migration architecture, chunk-based processing,
 * multi-threaded workers, and database infrastructure tooling for MySQL to PostgreSQL migrations.</p>
 */
@SpringBootApplication
@EnableConfigurationProperties(MigrationProperties.class)
public class ParallelDataMigratorApplication {

    public static void main(String[] args) {
        SpringApplication.exit(SpringApplication.run(ParallelDataMigratorApplication.class, args));
    }
}
