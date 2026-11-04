package com.medapp.backend.auth;

class EmailAlreadyRegisteredException extends RuntimeException {

    EmailAlreadyRegisteredException() {
        super("Email is already registered");
    }
}
