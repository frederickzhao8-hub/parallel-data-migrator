package com.parallel.datamigrator.cli;

import com.parallel.datamigrator.worker.MigrationOrchestrator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class CliRunner implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(CliRunner.class);

    private final CliParser cliParser;
    private final MigrationOrchestrator migrationOrchestrator;

    public CliRunner(CliParser cliParser, MigrationOrchestrator migrationOrchestrator) {
        this.cliParser = cliParser;
        this.migrationOrchestrator = migrationOrchestrator;
    }

    @Override
    public void run(ApplicationArguments args) {
        CliArguments cliArguments;
        try {
            cliArguments = cliParser.parse(args.getSourceArgs());
        } catch (IllegalArgumentException exception) {
            LOGGER.error(exception.getMessage());
            LOGGER.info(System.lineSeparator() + cliParser.usage());
            throw exception;
        }

        if (cliArguments.help()) {
            LOGGER.info(System.lineSeparator() + cliParser.usage());
            return;
        }

        if (cliArguments.command() == CliCommand.MIGRATE) {
            if (cliArguments.migrateAll()) {
                migrationOrchestrator.migrateAll();
            } else {
                migrationOrchestrator.migrateTable(cliArguments.tableName());
            }
        }
    }
}
