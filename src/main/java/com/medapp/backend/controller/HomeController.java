package com.medapp.backend.controller;

import com.medapp.backend.model.dto.AppInfo;
import com.medapp.backend.service.HomeService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Basic endpoint to verify that the application is up and running.
 */
@RestController
@RequestMapping("/api/v1")
public class HomeController {

    private final HomeService homeService;

    public HomeController(HomeService homeService) {
        this.homeService = homeService;
    }

    @GetMapping("/info")
    public AppInfo info() {
        return homeService.getAppInfo();
    }
}
