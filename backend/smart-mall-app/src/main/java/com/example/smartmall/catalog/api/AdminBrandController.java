package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.application.BrandAdministrationService;
import com.example.smartmall.catalog.application.BrandWriteService;
import com.example.smartmall.catalog.application.CreateBrandCommand;
import com.example.smartmall.catalog.application.UpdateBrandCommand;
import com.example.smartmall.catalog.application.UpdateBrandStatusCommand;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.BASE + "/admin/brands")
public class AdminBrandController {

    private final BrandAdministrationService brandAdministrationService;
    private final BrandWriteService brandWriteService;
    private final CurrentPrincipalProvider principals;

    public AdminBrandController(BrandAdministrationService brandAdministrationService,
            BrandWriteService brandWriteService, CurrentPrincipalProvider principals) {
        this.brandAdministrationService = brandAdministrationService;
        this.brandWriteService = brandWriteService;
        this.principals = principals;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<List<AdminBrandResponse>>> list() {
        List<AdminBrandResponse> response = brandAdministrationService.list().stream()
                .map(AdminBrandResponse::from)
                .toList();
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(response));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<AdminBrandResponse>> create(
            @Valid @RequestBody CreateBrandRequest request) {
        AdminBrandResponse response = AdminBrandResponse.from(
                brandWriteService.create(toCreateCommand(request)));
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{brandId}").buildAndExpand(response.id()).toUri();
        return ResponseEntity.created(location).header("Cache-Control", "no-store").body(ApiResponse.ok(response));
    }

    @PatchMapping("/{brandId}")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<AdminBrandResponse>> update(
            @PathVariable String brandId,
            @Valid @RequestBody UpdateBrandRequest request) {
        AdminBrandResponse response = AdminBrandResponse.from(
                brandWriteService.update(parseId(brandId), toUpdateCommand(request)));
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(response));
    }

    @PatchMapping("/{brandId}/status")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<AdminBrandResponse>> updateStatus(
            @PathVariable String brandId,
            @Valid @RequestBody UpdateBrandStatusRequest request) {
        AdminBrandResponse response = AdminBrandResponse.from(
                brandWriteService.updateStatus(parseId(brandId),
                        new UpdateBrandStatusCommand(request.enabled(), request.version(), currentActor())));
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(response));
    }

    @DeleteMapping("/{brandId}")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<Void> delete(
            @PathVariable String brandId,
            @RequestParam long version) {
        if (version < 0) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "version must be greater than or equal to 0.");
        }
        brandWriteService.delete(parseId(brandId), version, currentActor());
        return ResponseEntity.noContent().header("Cache-Control", "no-store").build();
    }

    private CreateBrandCommand toCreateCommand(CreateBrandRequest request) {
        return new CreateBrandCommand(request.code(), request.name(), request.description(),
                request.sort(), currentActor());
    }

    private UpdateBrandCommand toUpdateCommand(UpdateBrandRequest request) {
        var command = request.toCommand();
        return new UpdateBrandCommand(command.name(), command.descriptionSpecified(), command.description(),
                command.sortOrder(), command.expectedVersion(), currentActor());
    }

    private long currentActor() {
        return principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
    }

    private long parseId(String brandId) {
        try {
            long id = Long.parseUnsignedLong(brandId);
            if (id < 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException exception) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "brandId must be an unsigned integer within the supported ID range.");
        }
    }
}
