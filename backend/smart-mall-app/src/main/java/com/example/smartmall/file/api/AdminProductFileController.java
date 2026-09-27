package com.example.smartmall.file.api;

import com.example.smartmall.file.application.ManagedFileAccessService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.net.URI;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/admin/files")
public class AdminProductFileController {

    private final ManagedFileAccessService service;

    public AdminProductFileController(ManagedFileAccessService service) {
        this.service = service;
    }

    @GetMapping("/{fileId}/content")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<Void> content(@PathVariable String fileId) {
        URI location = service.createProductMediaUrl(parseId(fileId));
        return ResponseEntity.status(HttpStatus.TEMPORARY_REDIRECT)
                .location(location)
                .cacheControl(CacheControl.noStore())
                .build();
    }

    private long parseId(String fileId) {
        try {
            long id = Long.parseUnsignedLong(fileId);
            if (id < 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException exception) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "fileId must be an unsigned integer within the supported ID range.");
        }
    }
}
