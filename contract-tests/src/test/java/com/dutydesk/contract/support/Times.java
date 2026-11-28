package com.dutydesk.contract.support;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/**
 * Date-range parameters are local date-times without offset ("2026-11-28T12:00:00"), read in the zone of the
 * Time-Zone header. Ranges are built from timestamps the server returned, so client and server clocks may differ.
 */
public final class Times {

    private static final DateTimeFormatter LOCAL = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private Times() {
    }

    public static Instant instant(JsonNode dateTime) {
        return OffsetDateTime.parse(dateTime.asText()).toInstant();
    }

    public static String local(Instant instant, String zoneId) {
        return LocalDateTime.ofInstant(instant.truncatedTo(ChronoUnit.SECONDS), ZoneId.of(zoneId)).format(LOCAL);
    }

    public static String utc(Instant instant) {
        return local(instant, "UTC");
    }
}
