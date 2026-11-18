package com.medapp.backend.status;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class StatusServiceTests {

    @Test
    void returnsAppInfoWithStatusUp() {
        StatusService statusService = new StatusService("med-due-backend", "1.2.3");

        assertThat(statusService.getAppInfo()).isEqualTo(new AppInfo("med-due-backend", "1.2.3", "UP"));
    }
}
