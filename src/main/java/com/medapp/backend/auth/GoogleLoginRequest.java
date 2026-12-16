package com.medapp.backend.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

record GoogleLoginRequest(@NotBlank @Size(max = 8192) String idToken) {}
