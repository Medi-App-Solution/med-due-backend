package com.medapp.backend.auth;

class InvalidCredentialsException extends RuntimeException {

    InvalidCredentialsException() {
        super("Invalid email or password");
    }
}
