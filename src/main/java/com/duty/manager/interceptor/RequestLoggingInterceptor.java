package com.duty.manager.interceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Optional;

/**
 * One line per request at DEBUG (off by default, like the microservices, which do not log requests).
 * Enable with logging.level.REQUEST_LOG=DEBUG.
 */
@Component
public class RequestLoggingInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger("REQUEST_LOG");

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (log.isDebugEnabled()) {
            request.setAttribute("startTime", System.currentTimeMillis());
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        if (!log.isDebugEnabled() || !(request.getAttribute("startTime") instanceof Long startTime)) {
            return;
        }
        long duration = System.currentTimeMillis() - startTime;
        String principal = Optional.ofNullable(SecurityContextHolder.getContext().getAuthentication())
                .map(Authentication::getName).orElse("anonymous");
        log.debug("{\"endpoint\":\"{} {}\",\"status\":{},\"duration_ms\":{},\"user\":\"{}\"}",
                request.getMethod(), request.getRequestURI(),
                response.getStatus(), duration, principal);
    }
}
