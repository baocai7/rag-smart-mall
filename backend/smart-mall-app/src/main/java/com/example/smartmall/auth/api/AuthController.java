package com.example.smartmall.auth.api;

import com.example.smartmall.auth.application.AuthSessionService;
import com.example.smartmall.auth.application.AuthWorkflowService;
import com.example.smartmall.auth.application.InvalidSessionException;
import com.example.smartmall.auth.application.IssuedAuthSession;
import com.example.smartmall.auth.application.LoginUserCommand;
import com.example.smartmall.auth.application.RegisterUserCommand;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.Comparator;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/auth")
public class AuthController {

    private final AuthWorkflowService workflowService;
    private final AuthSessionService sessionService;
    private final AuthCookieManager cookieManager;
    private final CurrentPrincipalProvider currentPrincipalProvider;

    public AuthController(
            AuthWorkflowService workflowService,
            AuthSessionService sessionService,
            AuthCookieManager cookieManager,
            CurrentPrincipalProvider currentPrincipalProvider) {
        this.workflowService = workflowService;
        this.sessionService = sessionService;
        this.cookieManager = cookieManager;
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthSessionResponse>> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        IssuedAuthSession session = workflowService.register(
                new RegisterUserCommand(request.username(), request.phone(), request.password()),
                httpRequest.getRemoteAddr(),
                httpRequest.getHeader(HttpHeaders.USER_AGENT));
        cookieManager.write(httpResponse, session);
        return ResponseEntity
                .created(URI.create(ApiPaths.BASE + "/auth/me"))
                .body(ApiResponse.ok(AuthSessionResponse.from(session)));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthSessionResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        IssuedAuthSession session = workflowService.login(
                new LoginUserCommand(
                        request.account(), request.password(), httpRequest.getRemoteAddr()),
                httpRequest.getHeader(HttpHeaders.USER_AGENT));
        cookieManager.write(httpResponse, session);
        return ResponseEntity.ok(ApiResponse.ok(AuthSessionResponse.from(session)));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthSessionResponse>> refresh(
            HttpServletRequest request,
            HttpServletResponse response) {
        String refreshToken = cookieManager.refreshToken(request)
                .orElseThrow(InvalidSessionException::new);
        try {
            IssuedAuthSession session = sessionService.refresh(
                    refreshToken,
                    request.getRemoteAddr(),
                    request.getHeader(HttpHeaders.USER_AGENT));
            cookieManager.write(response, session);
            return ResponseEntity.ok(ApiResponse.ok(AuthSessionResponse.from(session)));
        } catch (InvalidSessionException exception) {
            cookieManager.clear(response);
            throw exception;
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            HttpServletRequest request,
            HttpServletResponse response) {
        sessionService.logout(cookieManager.refreshToken(request).orElse(null));
        cookieManager.clear(response);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @GetMapping("/me")
    @PreAuthorize("hasAuthority('catalog:read')")
    public ResponseEntity<ApiResponse<AuthUserResponse>> me(@AuthenticationPrincipal Jwt jwt) {
        CurrentPrincipal principal = currentPrincipalProvider.current()
                .orElseThrow(() -> new IllegalStateException("Authenticated principal is unavailable"));
        AuthUserResponse user = new AuthUserResponse(
                Long.toUnsignedString(principal.userId()),
                jwt.getClaimAsString("username"),
                principal.roles().stream().sorted().toList(),
                principal.permissions().stream().sorted(Comparator.naturalOrder()).toList());
        return ResponseEntity.ok(ApiResponse.ok(user));
    }
}
