package com.example.smartmall.bootstrap.security;

import com.example.smartmall.auth.api.AuthCookieManager;
import com.example.smartmall.bootstrap.web.ApiErrorWriter;
import com.example.smartmall.shared.api.ApiHeaders;
import com.example.smartmall.shared.error.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class CookieEndpointCsrfFilter extends OncePerRequestFilter {

    private static final Set<String> PROTECTED_PATHS = Set.of(
            "/api/v1/auth/refresh", "/api/v1/auth/logout");

    private final CorsProperties corsProperties;
    private final AuthCookieManager cookieManager;
    private final ApiErrorWriter errorWriter;

    public CookieEndpointCsrfFilter(
            CorsProperties corsProperties,
            AuthCookieManager cookieManager,
            ApiErrorWriter errorWriter) {
        this.corsProperties = corsProperties;
        this.cookieManager = cookieManager;
        this.errorWriter = errorWriter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equals(request.getMethod())
                || !PROTECTED_PATHS.contains(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        if (!trustedRequestOrigin(request) || !validCsrfToken(request)) {
            errorWriter.write(response, ErrorCode.ACCESS_DENIED, "CSRF validation failed.");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean trustedRequestOrigin(HttpServletRequest request) {
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin == null || origin.isBlank()) {
            origin = originFromReferer(request.getHeader(HttpHeaders.REFERER));
        }
        return origin != null && corsProperties.allowedOrigins().contains(origin);
    }

    private boolean validCsrfToken(HttpServletRequest request) {
        String header = request.getHeader(ApiHeaders.CSRF_TOKEN);
        String cookie = cookieManager.csrfToken(request).orElse(null);
        return header != null
                && cookie != null
                && MessageDigest.isEqual(
                        header.getBytes(StandardCharsets.UTF_8),
                        cookie.getBytes(StandardCharsets.UTF_8));
    }

    private String originFromReferer(String referer) {
        if (referer == null || referer.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(referer);
            if (uri.getScheme() == null || uri.getHost() == null || uri.getUserInfo() != null) {
                return null;
            }
            String port = uri.getPort() < 0 ? "" : ":" + uri.getPort();
            return uri.getScheme() + "://" + uri.getHost() + port;
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
