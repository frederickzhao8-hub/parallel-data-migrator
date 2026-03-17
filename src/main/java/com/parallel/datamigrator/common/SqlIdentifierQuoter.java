package com.parallel.datamigrator.common;

import java.util.Arrays;
import java.util.stream.Collectors;

public final class SqlIdentifierQuoter {

    private SqlIdentifierQuoter() {
    }

    public static String quote(String identifier, String quoteString) {
        if (identifier == null || identifier.isBlank()) {
            return identifier;
        }
        String normalizedQuote = quoteString == null ? "" : quoteString.trim();
        if (normalizedQuote.isEmpty()) {
            return identifier;
        }
        return Arrays.stream(identifier.split("\\."))
                .map(part -> normalizedQuote + part + normalizedQuote)
                .collect(Collectors.joining("."));
    }
}
