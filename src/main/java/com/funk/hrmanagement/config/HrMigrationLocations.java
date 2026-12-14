package com.funk.hrmanagement.config;

import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Archived SQL is only visible to Flyway for checksum validation of successful migrations. */
@Component
public final class HrMigrationLocations implements FlywayConfigurationCustomizer {
    private static final Map<Integer, String> REPLACEMENTS = Map.of(
            16, "V16__initial_schema_without_examples.sql",
            27, "V27__hr_roles_without_accounts.sql",
            30, "V30__recruit_without_examples.sql",
            35, "V35__job_position_columns.sql",
            42, "V42__contract_page_hr_er.sql",
            43, "V43__unique_retire_application.sql");

    @Override
    public void customize(FluentConfiguration configuration) {
        if (!"flyway_schema_history".equals(configuration.getTable())) {
            throw new IllegalStateException("请使用项目的 flyway_schema_history 迁移记录表");
        }
        var db = new JdbcTemplate(configuration.getDataSource());
        Map<Integer, String> applied = new HashMap<>();
        if (db.queryForObject("""
                SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = 'flyway_schema_history'
                """, Integer.class) > 0) {
            db.query("""
                    SELECT version, script FROM flyway_schema_history
                    WHERE success = 1 AND type = 'SQL' AND version REGEXP '^[0-9]{1,2}$'
                    """, rs -> {
                applied.put(rs.getInt("version"), rs.getString("script"));
            });
        }
        if (applied.keySet().stream().anyMatch(v -> v < 16) && !applied.containsKey(16)) {
            throw new IllegalStateException("检测到不完整的 V16 以前的库，请先核对结构与迁移历史，禁止自动重播演示数据");
        }
        if (!applied.containsKey(43) && db.queryForObject("""
                SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = 'hr_retire_record'
                """, Integer.class) > 0 && Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM hr_retire_record WHERE status IN (0, 1)
                               GROUP BY employee_id HAVING COUNT(*) > 1)
                """, Boolean.class))) {
            throw new IllegalStateException("存在同一员工的多条待审或待生效退休单，请核对后再升级，详见 deploy/seed/README.md");
        }
        configuration.locations(locations(applied).toArray(String[]::new))
                .baselineOnMigrate(false).outOfOrder(false).failOnMissingLocations(true);
    }

    static List<String> locations(Map<Integer, String> applied) {
        List<String> paths = new ArrayList<>();
        paths.add("classpath:db/upgrade");
        for (int version = 1; version <= 43; version++) {
            String current = REPLACEMENTS.get(version);
            String previous = applied.get(version);
            if (current != null && (previous == null || previous.equals(current))) {
                paths.add("classpath:db/current/v" + version);
            } else if (previous != null && (version <= 15 || current != null || (version >= 37 && version <= 41))) {
                paths.add("classpath:db/history/v" + version);
            }
        }
        return paths;
    }
}
