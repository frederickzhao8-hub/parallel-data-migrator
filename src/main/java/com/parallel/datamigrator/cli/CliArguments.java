package com.parallel.datamigrator.cli;

public record CliArguments(
        CliCommand command,
        boolean migrateAll,
        String tableName,
        boolean help
) {

    public static CliArguments forHelp() {
        return new CliArguments(null, false, null, true);
    }
}
