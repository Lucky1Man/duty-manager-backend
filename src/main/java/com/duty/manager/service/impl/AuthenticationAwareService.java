package com.duty.manager.service.impl;

import com.duty.manager.config.AuthenticatedParticipant;
import com.duty.manager.entity.Role;
import jakarta.annotation.Nullable;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

public class AuthenticationAwareService {

    public <T> T roleAwareCall(Function<Boolean, T> roleAwareFunction, @Nullable Role role) {
        boolean found = SecurityContextHolder.getContext().getAuthentication()
                .getAuthorities().stream()
                .anyMatch(authority -> {
                            if (role == null) {
                                return true;
                            } else {
                                return authority.getAuthority().equals(role.getAuthority());
                            }
                        }
                );
        return roleAwareFunction.apply(found);
    }

    public Authentication authAwareCall(Consumer<Authentication> authConsumer) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        authConsumer.accept(authentication);
        return authentication;
    }

    /** Id of the authenticated caller, taken from the token; null when the caller is not a token-authenticated participant. */
    public static UUID callerId(@NotNull Authentication authentication) {
        return authentication.getPrincipal() instanceof AuthenticatedParticipant participant ? participant.id() : null;
    }

    public boolean containsRole(@NotNull Authentication authentication, @Nullable Role role) {
        if (role == null) {
            return true;
        } else {
            return authentication.getAuthorities().stream()
                    .anyMatch(
                            authority -> authority.getAuthority().equals(role.getAuthority())
                    );
        }
    }

}
