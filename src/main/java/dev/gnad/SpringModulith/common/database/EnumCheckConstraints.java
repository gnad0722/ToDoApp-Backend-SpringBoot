package dev.gnad.SpringModulith.common.database;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Hibernate 6 creates a {@code CHECK (col IN (...))} constraint for every
 * {@code @Enumerated(EnumType.STRING)} column, but {@code ddl-auto: update} never
 * changes it afterwards. Adding a value to such an enum then makes every insert
 * of the new value fail. This rebuilds the constraint from the enum's current
 * values (PostgreSQL syntax), keeping the database check in sync with the code.
 */
public final class EnumCheckConstraints {

    private static final Logger log = LoggerFactory.getLogger(EnumCheckConstraints.class);
    private static final Pattern IDENTIFIER = Pattern.compile("[a-z_][a-z0-9_]*");

    private EnumCheckConstraints() {
    }

    /** Uses Hibernate's constraint name, {@code <table>_<column>_check}. */
    public static void sync(JdbcTemplate jdbc, String table, String column, Class<? extends Enum<?>> enumType) {
        if (!IDENTIFIER.matcher(table).matches() || !IDENTIFIER.matcher(column).matches()) {
            throw new IllegalArgumentException("Invalid table or column name: " + table + "." + column);
        }
        String constraint = table + "_" + column + "_check";
        // Enum constant names are Java identifiers, so they are safe inside quotes.
        String values = Arrays.stream(enumType.getEnumConstants())
                .map(e -> "'" + ((Enum<?>) e).name() + "'")
                .collect(Collectors.joining(", "));
        try {
            jdbc.execute("ALTER TABLE " + table + " DROP CONSTRAINT IF EXISTS " + constraint);
            jdbc.execute("ALTER TABLE " + table + " ADD CONSTRAINT " + constraint
                    + " CHECK (" + column + " IN (" + values + "))");
        } catch (Exception e) {
            // Never block startup over this; inserts of new values will fail visibly instead.
            log.warn("Could not update check constraint {} on {}: {}", constraint, table, e.getMessage());
        }
    }
}
