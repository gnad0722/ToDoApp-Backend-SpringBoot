package dev.gnad.SpringModulith.module.Collaboration.internal;

import dev.gnad.SpringModulith.common.database.EnumCheckConstraints;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.ActivityType;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Keeps list_activity.type's CHECK constraint in line with {@link ActivityType}. */
@Component
class CollaborationSchemaSync implements ApplicationRunner {

    private final JdbcTemplate jdbc;

    CollaborationSchemaSync(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        EnumCheckConstraints.sync(jdbc, "list_activity", "type", ActivityType.class);
    }
}
