package com.medapp.backend.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(properties = "app.push.cron=* * * * * *")
@ActiveProfiles("test")
class DisposalReminderScheduleTests {

    @MockitoBean
    private PushSender sender;

    @EnableConfigurationProperties(PushProperties.class)
    static class PropertiesOnly {}

    @Test
    void jobRunsOnTheConfiguredCron() {
        verify(sender, timeout(5000).atLeastOnce()).isEnabled();
    }

    @Test
    void runsDailyInTheMorningInZurichByDefault() {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withUserConfiguration(PropertiesOnly.class)
                .run(context -> {
                    PushProperties properties = context.getBean(PushProperties.class);
                    assertThat(properties.cron()).isEqualTo("0 0 8 * * *");
                    assertThat(properties.zone()).isEqualTo(ZoneId.of("Europe/Zurich"));
                    assertThat(properties.catchUpDays()).isEqualTo(3);
                });
    }

    @Test
    void catchUpWindowIsBounded() {
        assertThatThrownBy(() -> new PushProperties("-", ZoneId.of("UTC"), 15, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PushProperties("-", ZoneId.of("UTC"), -1, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
