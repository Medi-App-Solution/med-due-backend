package com.medapp.backend.auth;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final String dummyHash;

    AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException();
        }
        User user;
        try {
            user = userRepository.saveAndFlush(new User(null, email, passwordEncoder.encode(request.password())));
        } catch (DataIntegrityViolationException _) {
            // Concurrent registration with the same email hit the unique index.
            throw new EmailAlreadyRegisteredException();
        }
        return jwtService.issueToken(user);
    }

    @Transactional(readOnly = true)
    AuthResponse login(LoginRequest request) {
        Optional<User> user = userRepository
                .findByEmail(normalizeEmail(request.email()))
                .filter(account -> account.getPasswort() != null);
        // Always run a hash comparison so response times do not reveal whether an email exists.
        String hash = user.map(User::getPasswort).orElse(dummyHash);
        boolean passwordMatches = passwordEncoder.matches(request.password(), hash);
        if (user.isEmpty() || !passwordMatches) {
            throw new InvalidCredentialsException();
        }
        return jwtService.issueToken(user.get());
    }

    static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
