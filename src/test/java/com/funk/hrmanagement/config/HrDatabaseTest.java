package com.funk.hrmanagement.config;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = {
        "spring.datasource.url=${HR_PAYROLL_TEST_URL}",
        "spring.datasource.username=root",
        "spring.datasource.password=${HR_MYSQL_TEST_PASSWORD}",
        "spring.flyway.enabled=true",
        "mybatis-plus.configuration.log-impl=org.apache.ibatis.logging.nologging.NoLoggingImpl",
        "HR_BOOTSTRAP_ADMIN_PASSWORD=scratch-test-only",
        "livekit.recording-dir=target/recording-integration-test"
})
@EnabledIfEnvironmentVariable(named = "HR_PAYROLL_TEST_URL", matches = "jdbc:mysql://127[.]0[.]0[.]1:[0-9]+/hr_payroll_test[0-9]+[?].*")
public @interface HrDatabaseTest {}
