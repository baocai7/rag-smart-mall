package com.example.smartmall.admin.api;

import com.example.smartmall.auth.application.ReplaceUserRolesCommand;
import com.example.smartmall.auth.application.UserRoleAdministrationService;
import com.example.smartmall.auth.application.UserRoleChangeResult;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping(ApiPaths.BASE + "/admin/users")
public class AdminUserRoleController {

    private final UserRoleAdministrationService roleAdministrationService;
    private final CurrentPrincipalProvider currentPrincipalProvider;

    public AdminUserRoleController(
            UserRoleAdministrationService roleAdministrationService,
            CurrentPrincipalProvider currentPrincipalProvider) {
        this.roleAdministrationService = roleAdministrationService;
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    @PutMapping("/{userId}/roles")
    @PreAuthorize("hasAuthority('rbac:manage')")
    public ResponseEntity<ApiResponse<UserRoleResponse>> replaceRoles(
            @PathVariable String userId,
            @Valid @RequestBody ReplaceUserRolesRequest request) {
        CurrentPrincipal actor = currentPrincipalProvider.current()
                .filter(principal -> principal.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."));
        UserRoleChangeResult result = roleAdministrationService.replaceRoles(
                new ReplaceUserRolesCommand(
                        parseId(userId), request.roleCodes(), actor.userId(), actor.roles()));
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(UserRoleResponse.from(result)));
    }

    private long parseId(String value) {
        try {
            long id = Long.parseUnsignedLong(value.trim());
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (RuntimeException exception) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "userId must be a positive integer within the supported ID range.");
        }
    }
}
