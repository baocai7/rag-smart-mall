package com.example.smartmall.bootstrap.security;

import com.example.smartmall.auth.application.RbacService;
import com.example.smartmall.auth.domain.AuthorizationSnapshot;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.transaction.CannotCreateTransactionException;

@Component
public class RbacJwtAuthenticationConverter implements Converter<Jwt, JwtAuthenticationToken> {

    private final RbacService rbacService;

    public RbacJwtAuthenticationConverter(RbacService rbacService) {
        this.rbacService = rbacService;
    }

    @Override
    public JwtAuthenticationToken convert(Jwt jwt) {
        long userId = parseUserId(jwt.getSubject());
        AuthorizationSnapshot snapshot;
        try {
            snapshot = rbacService.findActiveAuthorization(userId)
                    .orElseThrow(() -> new BadCredentialsException("Account is unavailable"));
        } catch (DataAccessResourceFailureException | RecoverableDataAccessException
                | CannotCreateTransactionException unavailable) {
            // Security failures bypass MVC advice. Do not turn a DB outage into invalid credentials,
            // or retain driver messages/causes containing connection details in the auth failure.
            throw new AuthorizationDependencyUnavailableException();
        }

        Set<GrantedAuthority> authorities = new LinkedHashSet<>();
        snapshot.roles().stream()
                .sorted()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .forEach(authorities::add);
        snapshot.permissions().stream()
                .sorted()
                .map(SimpleGrantedAuthority::new)
                .forEach(authorities::add);
        return new JwtAuthenticationToken(jwt, authorities, snapshot.username());
    }

    private long parseUserId(String subject) {
        try {
            return Long.parseUnsignedLong(subject);
        } catch (RuntimeException exception) {
            throw new BadCredentialsException("JWT subject is invalid", exception);
        }
    }
}
