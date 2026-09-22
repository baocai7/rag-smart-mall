package com.example.smartmall.bootstrap.security;

import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
public class SpringSecurityCurrentPrincipalProvider implements CurrentPrincipalProvider {

    private static final String ROLE_PREFIX = "ROLE_";

    @Override
    public Optional<CurrentPrincipal> current() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken token)
                || !authentication.isAuthenticated()) {
            return Optional.empty();
        }

        long userId;
        try {
            userId = Long.parseUnsignedLong(token.getToken().getSubject());
        } catch (RuntimeException exception) {
            return Optional.empty();
        }

        Set<String> roles = new LinkedHashSet<>();
        Set<String> permissions = new LinkedHashSet<>();
        for (GrantedAuthority authority : token.getAuthorities()) {
            String value = authority.getAuthority();
            if (value.startsWith(ROLE_PREFIX)) {
                roles.add(value.substring(ROLE_PREFIX.length()));
            } else {
                permissions.add(value);
            }
        }
        return Optional.of(new CurrentPrincipal(userId, roles, permissions));
    }
}
