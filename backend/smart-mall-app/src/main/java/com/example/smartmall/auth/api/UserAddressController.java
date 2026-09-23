package com.example.smartmall.auth.api;

import com.example.smartmall.auth.application.CreateUserAddressCommand;
import com.example.smartmall.auth.application.UpdateUserAddressCommand;
import com.example.smartmall.auth.application.UserAddressService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.util.List;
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
        List<UserAddressResponse> addresses = addressService.list(currentUserId()).stream()
                .map(UserAddressResponse::from)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(addresses));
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
                .body(ApiResponse.ok(response));
    }

    @PatchMapping("/{addressId}")
    public ResponseEntity<ApiResponse<UserAddressResponse>> update(
            @PathVariable @Positive long addressId,
            @Valid @RequestBody UpdateUserAddressRequest request) {
        UserAddressResponse response = UserAddressResponse.from(addressService.update(
                new UpdateUserAddressCommand(
                        currentUserId(), addressId, request.receiver(), request.phone(),
                        request.provinceCode(), request.cityCode(), request.districtCode(),
                        request.detail(), request.addressLabel())));
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PatchMapping("/{addressId}/default")
    public ResponseEntity<ApiResponse<UserAddressResponse>> setDefault(
            @PathVariable @Positive long addressId) {
        return ResponseEntity.ok(ApiResponse.ok(UserAddressResponse.from(
                addressService.setDefault(currentUserId(), addressId))));
    }

    @DeleteMapping("/{addressId}")
    public ResponseEntity<Void> delete(@PathVariable @Positive long addressId) {
        addressService.delete(currentUserId(), addressId);
        return ResponseEntity.noContent().build();
    }

    private long currentUserId() {
        CurrentPrincipal principal = currentPrincipalProvider.current()
                .orElseThrow(() -> new IllegalStateException("Authenticated principal is unavailable"));
        return principal.userId();
    }
}
