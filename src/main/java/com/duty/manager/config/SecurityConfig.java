package com.duty.manager.config;

import com.duty.manager.entity.Role;
import jakarta.servlet.DispatcherType;
import lombok.Generated;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

@EnableWebSecurity
@Generated
@Configuration
public class SecurityConfig {

    private static final String ADMIN = Role.ADMIN.getName();
    private static final String PARTICIPANT = Role.PARTICIPANT.getName();
    private static final String[] TEMPLATES = {"/api/v1/templates", "/api/v1/templates/**"};

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final AuthenticationProvider authenticationProvider;
    private final ProblemResponseWriter problemResponseWriter;
    private final CorsConfigurationSource corsConfigurationSource;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          AuthenticationProvider authenticationProvider,
                          ProblemResponseWriter problemResponseWriter,
                          @Qualifier("corsConfigSource")
                          CorsConfigurationSource corsConfigurationSource) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.authenticationProvider = authenticationProvider;
        this.problemResponseWriter = problemResponseWriter;
        this.corsConfigurationSource = corsConfigurationSource;
    }

    /**
     * Rules are checked top to bottom and the first match wins, so the specific admin-only rules must come
     * before the generic "any participant may write" rule.
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(authorize -> authorize
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/jwt").permitAll()
                        .requestMatchers(HttpMethod.GET, "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/actuator/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/participants").hasRole(ADMIN)
                        .requestMatchers(HttpMethod.POST, TEMPLATES).hasRole(ADMIN)
                        .requestMatchers(HttpMethod.PUT, TEMPLATES).hasRole(ADMIN)
                        .requestMatchers(HttpMethod.DELETE, TEMPLATES).hasRole(ADMIN)
                        .requestMatchers(HttpMethod.GET, "/api/v1/**").authenticated()
                        .requestMatchers("/api/v1/**").hasAnyRole(ADMIN, PARTICIPANT)
                        .anyRequest().authenticated()
                )
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(new RestResponseAuthenticationEntryPoint(problemResponseWriter))
                        .accessDeniedHandler((request, response, denied) -> problemResponseWriter.write(
                                request, response, HttpStatus.FORBIDDEN,
                                "You are not allowed to perform this action"))
                )
                .authenticationProvider(authenticationProvider)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
