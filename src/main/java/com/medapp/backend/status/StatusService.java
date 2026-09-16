package com.medapp.backend.status;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class StatusService {

    private final String appName;
    private final String appVersion;

    public StatusService(@Value("${spring.application.name}") String appName,
                         @Value("${app.version}") String appVersion) {
        this.appName = appName;
        this.appVersion = appVersion;
    }

    public AppInfo getAppInfo() {
        return new AppInfo(appName, appVersion, "UP");
    }
}
