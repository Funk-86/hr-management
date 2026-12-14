package com.funk.hrmanagement.config;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** Optional first login for a new installation. Never updates or replaces existing users. */
@Component
@ConditionalOnProperty(name = "spring.flyway.enabled", matchIfMissing = true)
@RequiredArgsConstructor
public class InitialAdministrator implements ApplicationRunner {
    private final JdbcTemplate db;
    private final PasswordEncoder passwords;

    @Value("${HR_BOOTSTRAP_ADMIN_PASSWORD:}")
    private String initialPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!StringUtils.hasText(initialPassword)) {
            return;
        }
        Long role = db.queryForObject(
                "SELECT id FROM sys_role WHERE role_code = 'SUPER_ADMIN' AND deleted = 0 FOR UPDATE", Long.class);
        if (db.queryForObject("SELECT COUNT(*) FROM sys_user", Integer.class) != 0
                || db.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE script = ? AND success = 1",
                Integer.class, "V16__initial_schema_without_examples.sql") != 1) {
            return;
        }
        db.update("INSERT INTO sys_user (username, password, status) VALUES ('admin', ?, 1)",
                passwords.encode(initialPassword));
        db.update("INSERT INTO sys_user_role (user_id, role_id) SELECT id, ? FROM sys_user WHERE username = 'admin'", role);
    }
}
