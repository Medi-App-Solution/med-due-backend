package com.medapp.backend.service;

import com.medapp.backend.model.dto.AppInfo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Provides basic information about the running application.
 */
@Service
public class HomeService {

    private final String appName;
    private final String appVersion;

    public HomeService(@Value("${spring.application.name}") String appName,
                       @Value("${app.version}") String appVersion) {
        this.appName = appName;
        this.appVersion = appVersion;
    }

    public AppInfo getAppInfo() {
        return new AppInfo(appName, appVersion, "UP");
    }
}
