package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.application.KnowledgeFileReceptionService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping(ApiPaths.ADMIN + "/knowledge/sources/{sourceId}/versions")
public class AdminKnowledgeFileController {

    private final KnowledgeFileReceptionService service;

    public AdminKnowledgeFileController(
            KnowledgeFileReceptionService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('knowledge:manage')")
    public ResponseEntity<ApiResponse<KnowledgeFileReceptionResponse>> receive(
            @PathVariable String sourceId,
            @RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).header("Cache-Control","no-store")
                .body(ApiResponse.ok(KnowledgeFileReceptionResponse.from(
                        service.receive(parseId(sourceId), file))));
    }

    private long parseId(String value) {
        try {
            long id=Long.parseUnsignedLong(value);
            if(id<=0)throw new NumberFormatException();
            return id;
        } catch (NumberFormatException exception) {
            throw new com.example.smartmall.shared.error.ApiException(
                    com.example.smartmall.shared.error.ErrorCode.VALIDATION_FAILED,
                    "sourceId must be an unsigned integer within the supported ID range.");
        }
    }

}
