package com.duty.manager.config;

import com.duty.manager.service.impl.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

/**
 * Authenticates "Authorization: Bearer ..." requests from the token alone (participant id, email and roles are
 * signed claims), so no database lookup happens per request. A malformed, expired or foreign token, or one without
 * these claims, leaves the request unauthenticated, so protected endpoints answer 401 through the entry point.
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    static final String INVALID_TOKEN_ATTRIBUTE = JwtAuthenticationFilter.class.getName() + ".INVALID_TOKEN";

    private final JwtService jwtService;

    @Override
    protected void doFilterInternal(@NotNull HttpServletRequest request, @NotNull HttpServletResponse response,
                                    @NotNull FilterChain filterChain) throws ServletException, IOException {
        String authorizationHeader = request.getHeader("Authorization");
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")
                || SecurityContextHolder.getContext().getAuthentication() != null) {
            filterChain.doFilter(request, response);
            return;
        }
        String jwt = authorizationHeader.substring(7);
        try {
            Claims claims = jwtService.parse(jwt);
            String email = claims.getSubject();
            String participantId = claims.get(JwtService.PARTICIPANT_ID_CLAIM, String.class);
            List<?> roles = claims.get(JwtService.ROLES_CLAIM, List.class);
            if (email != null && participantId != null && roles != null) {
                UsernamePasswordAuthenticationToken authenticationToken = new UsernamePasswordAuthenticationToken(
                        new AuthenticatedParticipant(UUID.fromString(participantId), email), null,
                        roles.stream().map(role -> new SimpleGrantedAuthority(String.valueOf(role))).toList());
                authenticationToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authenticationToken);
            } else {
                request.setAttribute(INVALID_TOKEN_ATTRIBUTE, true);
            }
        } catch (JwtException | IllegalArgumentException e) {
            request.setAttribute(INVALID_TOKEN_ATTRIBUTE, true);
        }
        filterChain.doFilter(request, response);
    }
}
