package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.application.AttributeAdministrationService;
import com.example.smartmall.catalog.application.AttributeWriteService;
import com.example.smartmall.catalog.application.CreateAttributeCommand;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.BASE + "/admin/attributes")
public class AdminAttributeController {

    private final AttributeAdministrationService attributeAdministrationService;
    private final AttributeWriteService attributeWriteService;

    public AdminAttributeController(AttributeAdministrationService attributeAdministrationService,
            AttributeWriteService attributeWriteService) {
        this.attributeAdministrationService = attributeAdministrationService;
        this.attributeWriteService = attributeWriteService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<List<AdminAttributeResponse>>> list() {
        List<AdminAttributeResponse> response = attributeAdministrationService.list().stream()
                .map(AdminAttributeResponse::from)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<AdminAttributeResponse>> create(
            @Valid @RequestBody CreateAttributeRequest request) {
        AdminAttributeResponse response = AdminAttributeResponse.from(attributeWriteService.create(
                new CreateAttributeCommand(
                        request.code(), request.name(), request.valueType(),
                        request.unit(), request.options())));
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{attributeId}").buildAndExpand(response.id()).toUri();
        return ResponseEntity.created(location).body(ApiResponse.ok(response));
    }
}
