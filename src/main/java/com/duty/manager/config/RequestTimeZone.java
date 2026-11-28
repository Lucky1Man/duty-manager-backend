package com.duty.manager.config;

import org.springframework.format.datetime.standard.DateTimeContext;
import org.springframework.format.datetime.standard.DateTimeContextHolder;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

/**
 * The zone of the current request's Time-Zone header, UTC when absent. Times are stored in UTC; request
 * parameters are read in this zone and response times are shown in it.
 */
public final class RequestTimeZone {

    private RequestTimeZone() {
    }

    public static ZoneId current() {
        DateTimeContext context = DateTimeContextHolder.getDateTimeContext();
        return context != null && context.getTimeZone() != null ? context.getTimeZone() : ZoneOffset.UTC;
    }

    /** A UTC wall-clock time shown in the request zone. */
    public static ZonedDateTime fromUtc(LocalDateTime utc) {
        return utc == null ? null : utc.atZone(ZoneOffset.UTC).withZoneSameInstant(current());
    }

    /** A wall-clock time given in the request zone, converted to UTC. */
    public static LocalDateTime toUtc(LocalDateTime local) {
        return local == null ? null : local.atZone(current()).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }
}
