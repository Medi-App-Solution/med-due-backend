package com.medapp.backend.notification;

import com.medapp.backend.shared.exception.ResourceNotFoundException;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class DeviceTokenService {

    private final DeviceTokenRepository devices;
    private final Clock clock;

    DeviceTokenService(DeviceTokenRepository devices, Clock clock) {
        this.devices = devices;
        this.clock = clock;
    }

    /** Registers the token, or moves an existing one to this user. Safe for concurrent calls with the same token. */
    @Transactional
    DeviceTokenResponse register(Long userId, DeviceTokenRequest request) {
        Instant now = clock.instant();
        do {
            devices.insertIfAbsent(userId, request.token(), request.platform(), now);
            // Zero rows: the existing token was deleted between the two statements, so insert again.
        } while (devices.assign(userId, request.token(), request.platform(), now) == 0);
        Long id = devices.findByToken(request.token()).orElseThrow().getId();
        return new DeviceTokenResponse(id, request.platform());
    }

    void unregister(Long userId, Long id) {
        if (devices.deleteOwned(id, userId) == 0) {
            throw new ResourceNotFoundException("Device token " + id + " not found");
        }
    }
}
