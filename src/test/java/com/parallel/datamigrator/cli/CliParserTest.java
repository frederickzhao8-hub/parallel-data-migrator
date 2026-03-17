package com.parallel.datamigrator.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CliParserTest {

    private final CliParser cliParser = new CliParser();

    @Test
    void parsesTableMigrationCommand() {
        CliArguments arguments = cliParser.parse(new String[]{"migrate", "--table", "orders"});

        assertEquals(CliCommand.MIGRATE, arguments.command());
        assertEquals("orders", arguments.tableName());
        assertFalse(arguments.migrateAll());
        assertFalse(arguments.help());
    }

    @Test
    void parsesAllTablesMigrationCommand() {
        CliArguments arguments = cliParser.parse(new String[]{"migrate", "--all"});

        assertEquals(CliCommand.MIGRATE, arguments.command());
        assertTrue(arguments.migrateAll());
        assertEquals(null, arguments.tableName());
    }

    @Test
    void rejectsInvalidOptions() {
        assertThrows(IllegalArgumentException.class, () -> cliParser.parse(new String[]{"migrate", "--all", "--table", "orders"}));
    }
}
