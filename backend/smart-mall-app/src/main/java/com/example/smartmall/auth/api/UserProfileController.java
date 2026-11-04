package com.example.smartmall.auth.api;

import com.example.smartmall.auth.application.UpdateUserProfileCommand;
import com.example.smartmall.auth.application.UserProfileService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/users/me")
@PreAuthorize("hasRole('CUSTOMER')")
public class UserProfileController {

    private final UserProfileService profileService;
    private final CurrentPrincipalProvider currentPrincipalProvider;

    public UserProfileController(
            UserProfileService profileService,
            CurrentPrincipalProvider currentPrincipalProvider) {
        this.profileService = profileService;
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<UserProfileResponse>> get() {
        UserProfileResponse response = UserProfileResponse.from(profileService.get());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(response));
    }

    @PatchMapping
    public ResponseEntity<ApiResponse<UserProfileResponse>> update(
            @Valid @RequestBody UpdateUserProfileRequest request) {
        UserProfileResponse response = UserProfileResponse.from(profileService.update(
                new UpdateUserProfileCommand(currentUserId(), request.nickname(), request.version())));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(response));
    }

    private long currentUserId() {
        CurrentPrincipal principal = currentPrincipalProvider.current()
                .orElseThrow(() -> new IllegalStateException("Authenticated principal is unavailable"));
        return principal.userId();
    }
}
