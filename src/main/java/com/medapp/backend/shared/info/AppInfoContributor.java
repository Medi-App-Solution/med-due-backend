package com.medapp.backend.shared.info;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.info.Info;
import org.springframework.boot.actuate.info.InfoContributor;
import org.springframework.stereotype.Component;

@Component
public class AppInfoContributor implements InfoContributor {

    private final String appName;
    private final String appVersion;

    public AppInfoContributor(
            @Value("${spring.application.name}") String appName, @Value("${app.version}") String appVersion) {
        this.appName = appName;
        this.appVersion = appVersion;
    }

    @Override
    public void contribute(Info.Builder builder) {
        builder.withDetail(
                "app",
                Map.of(
                        "name", appName,
                        "version", appVersion,
                        "status", "UP"));
    }
}
