package com.example.smartmall.auth.api;

import com.example.smartmall.auth.application.IssuedAuthSession;
import com.example.smartmall.auth.application.AuthTokenProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
public class AuthCookieManager {

    public static final String COOKIE_PATH = "/api/v1/auth";

    private final AuthTokenProperties properties;
    private final Clock clock;

    public AuthCookieManager(AuthTokenProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public void write(HttpServletResponse response, IssuedAuthSession session) {
        Duration maxAge = Duration.between(clock.instant(), session.refreshTokenExpiresAt());
        clearLegacyCsrfCookie(response);
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(
                properties.refreshCookieName(), session.refreshToken(), maxAge, true).toString());
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(
                properties.csrfCookieName(), session.csrfToken(), maxAge, false).toString());
    }

    public void clear(HttpServletResponse response) {
        clearLegacyCsrfCookie(response);
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(
                properties.refreshCookieName(), "", Duration.ZERO, true).toString());
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(
                properties.csrfCookieName(), "", Duration.ZERO, false).toString());
    }

    public Optional<String> refreshToken(HttpServletRequest request) {
        return cookieValue(request, properties.refreshCookieName());
    }

    public Optional<String> csrfToken(HttpServletRequest request) {
        return cookieValue(request, properties.csrfCookieName());
    }

    private void clearLegacyCsrfCookie(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(properties.csrfCookieName(), "")
                .secure(properties.secureCookies()).sameSite("Strict").path(COOKIE_PATH)
                .maxAge(Duration.ZERO).build().toString());
    }

    private ResponseCookie cookie(
            String name,
            String value,
            Duration maxAge,
            boolean httpOnly) {
        return ResponseCookie.from(name, value)
                .httpOnly(httpOnly)
                .secure(properties.secureCookies())
                .sameSite("Strict")
                // The SPA must read the double-submit token after a full page reload.
                // Only the HttpOnly refresh credential is restricted to the auth path.
                .path(httpOnly ? COOKIE_PATH : "/")
                .maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge)
                .build();
    }

    private Optional<String> cookieValue(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        return Arrays.stream(cookies)
                .filter(cookie -> name.equals(cookie.getName()))
                .map(Cookie::getValue)
                .filter(value -> value != null && !value.isBlank())
                .findFirst();
    }
}
