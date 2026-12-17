package com.medapp.backend.notification;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

record DeviceTokenRequest(
        @NotNull @Size(max = 512) @Pattern(regexp = "[\\x21-\\x7E]+", message = "must be a push registration token")
        String token,

        @NotNull @Pattern(regexp = "ANDROID|IOS|WEB", message = "must be ANDROID, IOS or WEB")
        String platform) {}
