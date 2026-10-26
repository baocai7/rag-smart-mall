package com.example.smartmall.bootstrap.security;

import com.example.smartmall.bootstrap.web.ApiErrorWriter;
import com.example.smartmall.shared.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import org.springframework.http.HttpHeaders;

@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ApiErrorWriter errorWriter;

    public RestAuthenticationEntryPoint(ApiErrorWriter errorWriter) {
        this.errorWriter = errorWriter;
    }

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authenticationException) throws IOException {
        if (authenticationException instanceof AuthorizationDependencyUnavailableException) {
            response.setHeader(HttpHeaders.RETRY_AFTER, "1");
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            errorWriter.write(response, ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "Authorization is temporarily unavailable. Please retry shortly.");
            return;
        }
        errorWriter.write(response, ErrorCode.UNAUTHORIZED, "Authentication is required.");
    }
}
