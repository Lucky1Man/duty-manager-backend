package com.duty.manager.config;

import org.springframework.security.core.AuthenticatedPrincipal;

import java.util.UUID;

/**
 * The caller as stated by a valid JWT: no database lookup per request. getName() is the email, as before.
 */
public record AuthenticatedParticipant(UUID id, String email) implements AuthenticatedPrincipal {

    @Override
    public String getName() {
        return email;
    }
}
