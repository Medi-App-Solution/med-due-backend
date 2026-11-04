package com.medapp.backend.auth;

record AuthResponse(String accessToken, String tokenType, long expiresIn) {
}
