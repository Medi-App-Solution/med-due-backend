package com.medapp.backend.auth;

import com.medapp.backend.auth.GoogleIdTokenVerifier.GoogleIdentity;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
class GoogleAuthService {

    private final GoogleIdTokenVerifier verifier;
    private final UserRepository users;
    private final JwtService jwtService;

    GoogleAuthService(GoogleIdTokenVerifier verifier, UserRepository users, JwtService jwtService) {
        this.verifier = verifier;
        this.users = users;
        this.jwtService = jwtService;
    }

    AuthResponse login(String idToken) {
        GoogleIdentity identity = verifier.verify(idToken);
        User user = users.findByGoogleSubject(identity.subject()).orElseGet(() -> register(identity));
        return jwtService.issueToken(user);
    }

    private User register(GoogleIdentity identity) {
        try {
            return users.saveAndFlush(User.fromGoogle(identity.email(), identity.subject()));
        } catch (DataIntegrityViolationException ex) {
            // The insert transaction has rolled back. A concurrent sign-in may have created the same Google account.
            return users.findByGoogleSubject(identity.subject()).orElseThrow(() -> {
                if (users.existsByEmail(identity.email())) {
                    return new EmailAlreadyRegisteredException();
                }
                return ex;
            });
        }
    }
}
