package com.funk.hrmanagement.config;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Runs only against an explicitly supplied, empty scratch schema. */
@EnabledIfEnvironmentVariable(named = "HR_MYSQL_TEST_URL", matches = "jdbc:mysql://127[.]0[.]0[.]1:[0-9]+/hr_fix_test[0-9]*[?].*")
class DatabaseMigrationTest {
    @Test
    void emptyDatabaseMigratesWithoutDemoRowsOrChangingSchemas() {
        var ds = new DriverManagerDataSource(System.getenv("HR_MYSQL_TEST_URL"), "root",
                System.getenv("HR_MYSQL_TEST_PASSWORD"));
        var db = new JdbcTemplate(ds);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()", Integer.class)).isZero();
        var config = Flyway.configure().dataSource(ds);
        new HrMigrationLocations().customize(config);
        config.target("26").load().migrate();
        for (String table : new String[]{"hr_task", "hr_employee", "sys_user", "hr_salary"}) {
            assertThat(db.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class)).as(table).isZero();
        }
        // Reproduce a real legacy SQL entry and checksum, without editing Flyway's history table.
        Flyway.configure().dataSource(ds).locations("classpath:db/current/v16", "classpath:db/upgrade",
                "classpath:db/history/v27").target("27").load().migrate();
        var legacy = Flyway.configure().dataSource(ds);
        new HrMigrationLocations().customize(legacy);
        legacy.target("36").load().migrate();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM hr_job_post", Integer.class)).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM sys_user", Integer.class)).isEqualTo(3);
        // These examples used to match V38's prefix, V39's question mark, and V40's fixed ID.
        db.update("INSERT INTO sys_user(id, username, password) VALUES (2333, 'keep-me', 'unused')");
        db.update("INSERT INTO hr_job_post(title) VALUES ('Support?')");
        db.update("INSERT INTO hr_employee(emp_no, name, dept_id, position_id, hire_date) "
                + "VALUES ('20260001', 'Existing', 1, 1, '2026-01-01')");
        db.update("INSERT INTO hr_pension_grade(min_years, max_years, monthly_amount) VALUES (1, 3, 1)");
        int grades = db.queryForObject("SELECT COUNT(*) FROM hr_pension_grade", Integer.class);
        db.update("INSERT INTO hr_retire_record(employee_id,retire_date,status) "
                + "VALUES (12,'2026-12-01',0),(12,'2026-12-02',1)");
        assertThatThrownBy(() -> new HrMigrationLocations().customize(Flyway.configure().dataSource(ds)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("退休单");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM hr_retire_record", Integer.class)).isEqualTo(2);
        db.update("UPDATE hr_retire_record SET status=3 WHERE employee_id=12 AND status=0");
        db.update("""
                INSERT INTO wf_task(biz_type,biz_id,node_seq,node_code,assignee_role,status,action_emp_id,action_user_id)
                VALUES ('RETIRE',1,1,'MANAGER',NULL,1,777,888),('RETIRE',1,2,'HR','HR_COMP',0,NULL,NULL),
                       ('LEAVE',77,1,'MANAGER',NULL,0,NULL,NULL),('LEAVE',77,2,'HR','HR_COMP',0,NULL,NULL)
                """);
        var upgrade = Flyway.configure().dataSource(ds);
        new HrMigrationLocations().customize(upgrade);
        upgrade.load().migrate();
        assertThat(db.queryForList("SELECT username FROM sys_user", String.class))
                .containsExactlyInAnyOrder("keep-me", "hr_comp", "hr_er", "hr_ssc");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM hr_retire_record", Integer.class)).isEqualTo(2);
        assertThat(db.queryForList("SELECT title FROM hr_job_post", String.class)).containsExactly("Support?");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM hr_pension_grade", Integer.class)).isEqualTo(grades);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM hr_employee", Integer.class)).isEqualTo(4);
        assertThat(db.queryForObject("SELECT manager_employee_id FROM hr_employee WHERE emp_no='20260001'",
                Long.class)).isNull();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM wf_task WHERE activated_at IS NOT NULL", Integer.class))
                .as("每张历史申请只激活当前待审的节点").isEqualTo(2);
        assertThat(db.queryForObject("""
                SELECT COUNT(*) FROM wf_task WHERE biz_type='RETIRE' AND node_seq=2 AND assignee_role='HR_ER'
                  AND activated_at IS NOT NULL AND previous_emp_id=777 AND previous_user_id=888 AND route_version=0
                """, Integer.class)).isOne();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM wf_delivery", Integer.class)).isZero();
        var restart = Flyway.configure().dataSource(ds);
        new HrMigrationLocations().customize(restart);
        assertThat(restart.load().migrate().migrationsExecuted).isZero();
    }
}
