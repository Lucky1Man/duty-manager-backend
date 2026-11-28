package com.duty.manager.dto;

import java.time.ZonedDateTime;

/** Response of POST /api/v1/auth/jwt. */
public record LoginResponseDTO(String token, ZonedDateTime expiresAt, GetParticipantDTO participant) {
}
