package com.duty.manager.service.impl;

import com.duty.manager.config.RequestTimeZone;
import com.duty.manager.dto.GetParticipantDTO;
import com.duty.manager.dto.LoginResponseDTO;
import com.duty.manager.service.ParticipantService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import java.security.Key;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

@Service
public class JwtService {

    /** Claim with the participant id. */
    public static final String PARTICIPANT_ID_CLAIM = "pid";
    /** Claim with the granted authorities, for example ["ROLE_ADMIN"]. */
    public static final String ROLES_CLAIM = "roles";

    private final Key signingKey;

    private final Long expirationTime;

    private final ParticipantService participantService;

    public JwtService(@Qualifier("jwtKey") String jwtKey, @Qualifier("expirationTime") Long expirationTime,
                      ParticipantService participantService) {
        this.signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtKey));
        this.expirationTime = expirationTime;
        this.participantService = participantService;
    }

    public LoginResponseDTO generateToken(Map<String, Object> extraClaims, UserDetails userDetails) {
        GetParticipantDTO participant = participantService.getParticipantByEmail(userDetails.getUsername());
        Map<String, Object> claims = new HashMap<>(extraClaims);
        claims.put(PARTICIPANT_ID_CLAIM, participant.getId().toString());
        claims.put(ROLES_CLAIM, userDetails.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList());
        Date expiresAt = new Date(System.currentTimeMillis() + expirationTime);
        String jwt = Jwts.builder()
                .setClaims(claims)
                .setSubject(userDetails.getUsername())
                .setIssuedAt(new Date())
                .setExpiration(expiresAt)
                .signWith(signingKey, SignatureAlgorithm.HS256)
                .compact();
        return new LoginResponseDTO(jwt, expiresAt.toInstant().atZone(RequestTimeZone.current()), participant);
    }

    public LoginResponseDTO generateToken(UserDetails userDetails) {
        return generateToken(new HashMap<>(), userDetails);
    }

    /**
     * Verifies the signature and expiry in one pass and returns the claims.
     * Throws a JwtException (or IllegalArgumentException) for any invalid token.
     */
    public Claims parse(String token) {
        return extractAllClaims(token);
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(signingKey)
                .build()
                .parseClaimsJws(token)
                .getBody();
    }
}
