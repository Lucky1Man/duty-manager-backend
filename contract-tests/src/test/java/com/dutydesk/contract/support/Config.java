package com.dutydesk.contract.support;

import java.time.Duration;

/**
 * Everything the suite needs to know about the system under test. Each value can be set with a system
 * property (-DbaseUrl=...) or an environment variable (BASE_URL=...).
 */
public final class Config {

    public static final String BASE_URL = stripTrailingSlash(value("baseUrl", "BASE_URL", "http://localhost:8080"));

    public static final String ADMIN_EMAIL = value("adminEmail", "ADMIN_EMAIL", "admin@dutydesk.com");
    public static final String ADMIN_PASSWORD = value("adminPassword", "ADMIN_PASSWORD", "Admin1-");

    /** Account with the GUEST role. Guest tests are skipped when it cannot log in. */
    public static final String GUEST_EMAIL = value("guestEmail", "GUEST_EMAIL", "guest@dutydesk.com");
    public static final String GUEST_PASSWORD = value("guestPassword", "GUEST_PASSWORD", "Guest1-");

    /**
     * How long reads that depend on data owned by another context may take to catch up. The monolith is
     * consistent immediately; an event-driven implementation needs a few hundred milliseconds.
     */
    public static final Duration EVENTUAL_TIMEOUT =
            Duration.ofMillis(Long.parseLong(value("eventualTimeoutMs", "EVENTUAL_TIMEOUT_MS", "5000")));

    private Config() {
    }

    private static String value(String property, String env, String fallback) {
        String fromProperty = System.getProperty(property);
        if (fromProperty != null && !fromProperty.isBlank()) {
            return fromProperty;
        }
        String fromEnv = System.getenv(env);
        return fromEnv != null && !fromEnv.isBlank() ? fromEnv : fallback;
    }

    private static String stripTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
