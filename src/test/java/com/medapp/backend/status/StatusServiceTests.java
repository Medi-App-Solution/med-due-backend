package com.medapp.backend.status;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StatusServiceTests {

    @Test
    void returnsAppInfoWithStatusUp() {
        StatusService statusService = new StatusService("med-due-backend", "1.2.3");

        assertThat(statusService.getAppInfo())
                .isEqualTo(new AppInfo("med-due-backend", "1.2.3", "UP"));
    }
}
