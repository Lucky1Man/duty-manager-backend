package com.duty.manager.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.format.datetime.standard.DateTimeContext;
import org.springframework.format.datetime.standard.DateTimeContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.DateTimeException;
import java.time.ZoneId;

/**
 * Reads the optional Time-Zone header (an IANA zone id such as "Europe/Kyiv") for the current request only.
 * The context is always cleared afterwards, because server threads are reused by later requests.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class TimeZoneFilter extends OncePerRequestFilter {

    private final ProblemResponseWriter problemResponseWriter;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String timeZoneHeader = request.getHeader("Time-Zone");
        DateTimeContextHolder.resetDateTimeContext();
        try {
            if (timeZoneHeader != null) {
                DateTimeContext dateTimeContext = new DateTimeContext();
                dateTimeContext.setTimeZone(ZoneId.of(timeZoneHeader));
                DateTimeContextHolder.setDateTimeContext(dateTimeContext);
            }
        } catch (DateTimeException e) {
            problemResponseWriter.write(request, response, HttpStatus.BAD_REQUEST,
                    "Time-Zone header must be a valid zone id, e.g. Europe/Kyiv");
            return;
        }
        try {
            filterChain.doFilter(request, response);
        } finally {
            DateTimeContextHolder.resetDateTimeContext();
        }
    }
}
