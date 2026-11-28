package com.dutydesk.contract.support;

import java.util.UUID;

/** A logged-in user. */
public record Session(UUID id, String email, String password, String fullName, String jwt) {
}
