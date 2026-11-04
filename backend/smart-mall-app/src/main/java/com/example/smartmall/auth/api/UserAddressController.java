package com.example.smartmall.auth.api;

import com.example.smartmall.auth.application.CreateUserAddressCommand;
import com.example.smartmall.auth.application.UpdateUserAddressCommand;
import com.example.smartmall.auth.application.UserAddressService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping(ApiPaths.BASE + "/users/me/addresses")
@PreAuthorize("hasRole('CUSTOMER')")
public class UserAddressController {

    private final UserAddressService addressService;
    private final CurrentPrincipalProvider currentPrincipalProvider;

    public UserAddressController(
            UserAddressService addressService,
            CurrentPrincipalProvider currentPrincipalProvider) {
        this.addressService = addressService;
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<UserAddressResponse>>> list() {
        List<UserAddressResponse> addresses = addressService.list().stream()
                .map(UserAddressResponse::from)
                .toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(addresses));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<UserAddressResponse>> create(
            @Valid @RequestBody CreateUserAddressRequest request) {
        long userId = currentUserId();
        UserAddressResponse response = UserAddressResponse.from(addressService.create(
                new CreateUserAddressCommand(
                        userId, request.receiver(), request.phone(), request.provinceCode(),
                        request.cityCode(), request.districtCode(), request.detail(),
                        request.addressLabel(), request.defaultAddress())));
        return ResponseEntity
                .created(URI.create(ApiPaths.BASE + "/users/me/addresses/" + response.id()))
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(response));
    }

    @PatchMapping("/{addressId}")
    public ResponseEntity<ApiResponse<UserAddressResponse>> update(
            @PathVariable String addressId,
            @Valid @RequestBody UpdateUserAddressRequest request) {
        UserAddressResponse response = UserAddressResponse.from(addressService.update(
                new UpdateUserAddressCommand(
                        currentUserId(), parseAddressId(addressId), request.receiver(), request.phone(),
                        request.provinceCode(), request.cityCode(), request.districtCode(),
                        request.detail(), request.addressLabel())));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(response));
    }

    @PatchMapping("/{addressId}/default")
    public ResponseEntity<ApiResponse<UserAddressResponse>> setDefault(
            @PathVariable String addressId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                UserAddressResponse.from(addressService.setDefault(currentUserId(), parseAddressId(addressId)))));
    }

    @DeleteMapping("/{addressId}")
    public ResponseEntity<Void> delete(@PathVariable String addressId) {
        addressService.delete(currentUserId(), parseAddressId(addressId));
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    private long currentUserId() {
        CurrentPrincipal principal = currentPrincipalProvider.current()
                .orElseThrow(() -> new IllegalStateException("Authenticated principal is unavailable"));
        return principal.userId();
    }

    private long parseAddressId(String value) {
        try {
            long id = Long.parseUnsignedLong(value.trim());
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (RuntimeException exception) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "addressId must be a positive integer within the supported ID range.");
        }
    }
}
