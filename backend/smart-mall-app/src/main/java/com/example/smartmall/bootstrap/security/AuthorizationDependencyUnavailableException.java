package com.example.smartmall.bootstrap.security;

import org.springframework.security.core.AuthenticationException;

/** Internal marker for a validated JWT whose database-backed authorities cannot be loaded. */
public final class AuthorizationDependencyUnavailableException extends AuthenticationException {
    private static final long serialVersionUID = 1L;

    public AuthorizationDependencyUnavailableException() {
        super("Authorization is temporarily unavailable. Please retry shortly.");
    }
}
