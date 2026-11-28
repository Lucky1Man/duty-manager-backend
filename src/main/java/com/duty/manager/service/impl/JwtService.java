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
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import java.security.Key;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

@Service
public class JwtService {

    private final String jwtKey;

    private final Long expirationTime;

    private final ParticipantService participantService;

    public JwtService(@Qualifier("jwtKey") String jwtKey, @Qualifier("expirationTime") Long expirationTime,
                      ParticipantService participantService) {
        this.jwtKey = jwtKey;
        this.expirationTime = expirationTime;
        this.participantService = participantService;
    }

    public String extractUserName(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public <T> T extractClaim(String token, Function<Claims, T> claimResolver) {
        Claims claims = extractAllClaims(token);
        return claimResolver.apply(claims);
    }

    public LoginResponseDTO generateToken(Map<String, Object> extraClaims, UserDetails userDetails) {
        GetParticipantDTO participant = participantService.getParticipantByEmail(userDetails.getUsername());
        Date expiresAt = new Date(System.currentTimeMillis() + expirationTime);
        String jwt = Jwts.builder()
                .setClaims(extraClaims)
                .setSubject(userDetails.getUsername())
                .setIssuedAt(new Date())
                .setExpiration(expiresAt)
                .signWith(getSigningKey(), SignatureAlgorithm.HS256)
                .compact();
        return new LoginResponseDTO(jwt, expiresAt.toInstant().atZone(RequestTimeZone.current()), participant);
    }

    public LoginResponseDTO generateToken(UserDetails userDetails) {
        return generateToken(new HashMap<>(), userDetails);
    }

    public boolean isTokenValid(String token, UserDetails userDetails) {
        String username = extractUserName(token);
        return (username.equals(userDetails.getUsername())) && !isTokenExpired(token);
    }

    private boolean isTokenExpired(String token) {
        return extractClaim(token, Claims::getExpiration).before(new Date());
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(getSigningKey())
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    private Key getSigningKey() {
        byte[] keyBytes = Decoders.BASE64.decode(jwtKey);
        return Keys.hmacShaKeyFor(keyBytes);
    }
}
