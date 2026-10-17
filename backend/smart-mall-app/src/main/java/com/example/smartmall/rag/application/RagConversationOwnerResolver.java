package com.example.smartmall.rag.application;

import com.example.smartmall.auth.application.AuthTokenProperties;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/** Converts the authenticated application principal into the RAG ownership proof. */
@Component
public class RagConversationOwnerResolver {

    private final CurrentPrincipalProvider principalProvider;
    private final AuthTokenProperties tokenProperties;
    private final SecureRandom secureRandom;

    public RagConversationOwnerResolver(CurrentPrincipalProvider principalProvider,
            AuthTokenProperties tokenProperties, SecureRandom secureRandom) {
        this.principalProvider = principalProvider;
        this.tokenProperties = tokenProperties;
        this.secureRandom = secureRandom;
    }

    public ConversationOwner requireAuthenticatedOwner() {
        return principalProvider.current()
                .map(principal -> new ConversationOwner(principal.userId(), null))
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED,
                        "Authentication is required for a persistent assistant session."));
    }

    public ConversationOwner resolve(HttpServletRequest request, HttpServletResponse response) {
        Optional<ConversationOwner> authenticated = authenticatedOwner();
        if (authenticated.isPresent()) {
            return authenticated.get();
        }
        String token = cookieValue(request).orElse(null);
        if (!isValidGuestToken(token)) {
            byte[] raw = new byte[32];
            secureRandom.nextBytes(raw);
            token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
            response.addHeader(HttpHeaders.SET_COOKIE, guestCookie(token).toString());
        }
        return new ConversationOwner(null, sha256(token));
    }

    /** Resolves an existing owner proof without minting a new guest cookie. */
    public ConversationOwner resolveExisting(HttpServletRequest request) {
        Optional<ConversationOwner> authenticated = authenticatedOwner();
        if (authenticated.isPresent()) {
            return authenticated.get();
        }
        String token = cookieValue(request).orElseThrow(() ->
                new ApiException(ErrorCode.UNAUTHORIZED, "A valid conversation owner is required."));
        return new ConversationOwner(null, sha256(token));
    }

    /** Extracts the current guest proof even when a JWT is also present for an ownership claim. */
    public ConversationOwner resolveGuestOwner(HttpServletRequest request) {
        String token = cookieValue(request).orElseThrow(() ->
                new ApiException(ErrorCode.UNAUTHORIZED, "A valid guest conversation owner is required."));
        return new ConversationOwner(null, sha256(token));
    }

    private Optional<ConversationOwner> authenticatedOwner() {
        return principalProvider.current()
                .map(principal -> new ConversationOwner(principal.userId(), null));
    }

    private Optional<String> cookieValue(HttpServletRequest request) {
        Cookie[] cookies = request == null ? null : request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        return Arrays.stream(cookies)
                .filter(cookie -> "rag_guest_key".equals(cookie.getName()))
                .map(Cookie::getValue)
                .filter(this::isValidGuestToken)
                .findFirst();
    }

    private boolean isValidGuestToken(String token) {
        if (token == null || token.length() != 43 || !token.matches("[A-Za-z0-9_-]{43}")) {
            return false;
        }
        try {
            return Base64.getUrlDecoder().decode(token).length == 32;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private ResponseCookie guestCookie(String token) {
        return ResponseCookie.from("rag_guest_key", token)
                .httpOnly(true)
                .secure(tokenProperties.secureCookies())
                .sameSite("Strict")
                .path("/api/v1/assistant")
                .maxAge(Duration.ofDays(30))
                .build();
    }

    private byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required.", exception);
        }
    }
}
