package com.duty.manager.controller;

import com.duty.manager.dto.AuthenticationRequestDTO;
import com.duty.manager.dto.LoginResponseDTO;
import com.duty.manager.service.impl.JwtService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth")
public class AuthenticationController {

    private final AuthenticationManager authenticationManager;
    private final UserDetailsService userDetailsService;
    private final JwtService jwtService;

    @PostMapping("/jwt")
    @Operation(description = "Logs in. Returns a JWT, its expiry and the logged-in participant. 401 on wrong credentials.")
    public LoginResponseDTO login(@RequestBody AuthenticationRequestDTO authenticationRequest) {
        authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(
                authenticationRequest.getEmail(), authenticationRequest.getPassword()));
        return jwtService.generateToken(userDetailsService.loadUserByUsername(authenticationRequest.getEmail()));
    }

}
