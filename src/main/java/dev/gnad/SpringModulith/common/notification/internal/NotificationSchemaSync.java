package dev.gnad.SpringModulith.common.notification.internal;

import dev.gnad.SpringModulith.common.database.EnumCheckConstraints;
import dev.gnad.SpringModulith.common.notification.domain.MessageType;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Keeps notification.type's CHECK constraint in line with {@link MessageType}. */
@Component
class NotificationSchemaSync implements ApplicationRunner {

    private final JdbcTemplate jdbc;

    NotificationSchemaSync(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        EnumCheckConstraints.sync(jdbc, "notification", "type", MessageType.class);
    }
}
