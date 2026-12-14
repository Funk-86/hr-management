package com.funk.hrmanagement.config;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class HrMigrationLocationsTest {
    @Test
    void newInstallDoesNotDiscoverDemoOrCleanupScripts() {
        assertThat(HrMigrationLocations.locations(Map.of()))
                .noneMatch(location -> location.contains("history"))
                .contains("classpath:db/current/v16", "classpath:db/current/v43");
    }

    @Test
    void onlySuccessfulOldVersionsAreIncludedForValidation() {
        var locations = HrMigrationLocations.locations(Map.of(
                27, "V27__hr_role_split_ssc_comp_er.sql",
                37, "V37__seed_demo_scale_data.sql",
                42, "V42__contract_page_hr_er.sql"));
        assertThat(locations).contains("classpath:db/history/v27", "classpath:db/history/v37",
                "classpath:db/current/v30", "classpath:db/current/v42", "classpath:db/current/v43")
                .doesNotContain("classpath:db/current/v27", "classpath:db/history/v42");
        assertThat(locations).filteredOn(s -> s.contains("history")).hasSize(2);
    }
}
