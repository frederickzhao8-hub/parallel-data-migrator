package com.parallel.datamigrator.cli;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class CliParser {

    public CliArguments parse(String[] args) {
        if (args == null || args.length == 0) {
            return CliArguments.forHelp();
        }

        Set<String> flags = new HashSet<>(Arrays.asList(args));
        if (flags.contains("--help") || flags.contains("-h")) {
            return CliArguments.forHelp();
        }

        String commandName = args[0];
        if (!"migrate".equalsIgnoreCase(commandName)) {
            throw new IllegalArgumentException("Unsupported command: " + commandName);
        }

        boolean migrateAll = false;
        String tableName = null;
        for (int index = 1; index < args.length; index++) {
            String token = args[index];
            if ("--all".equals(token)) {
                migrateAll = true;
            } else if ("--table".equals(token)) {
                if (index + 1 >= args.length) {
                    throw new IllegalArgumentException("Missing value for --table");
                }
                tableName = args[++index];
            } else {
                throw new IllegalArgumentException("Unsupported option: " + token);
            }
        }

        if (migrateAll == (tableName != null)) {
            throw new IllegalArgumentException("Use exactly one of --all or --table <name>");
        }

        return new CliArguments(CliCommand.MIGRATE, migrateAll, tableName, false);
    }

    public String usage() {
        return """
                Usage:
                  migrate --table <table_name>
                  migrate --all
                """;
    }
}
