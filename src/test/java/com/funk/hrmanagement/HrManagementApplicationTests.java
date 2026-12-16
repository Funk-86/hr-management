package com.funk.hrmanagement;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "spring.flyway.enabled=false", "hr.workflow.sync-on-startup=false",
        "hr.workflow.mail-enabled=false", "hr.workflow.reconcile-delay-ms=3600000"
})
class HrManagementApplicationTests {

    @Test
    void contextLoads() {
    }

}
