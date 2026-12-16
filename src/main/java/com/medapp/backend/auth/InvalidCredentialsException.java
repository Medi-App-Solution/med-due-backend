package com.medapp.backend.auth;

class InvalidCredentialsException extends RuntimeException {

    InvalidCredentialsException() {
        this("Invalid email or password");
    }

    InvalidCredentialsException(String message) {
        super(message);
    }
}
