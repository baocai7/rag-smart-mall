package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.application.DictionaryService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping(ApiPaths.BASE + "/dictionaries")
public class DictionaryController {

    private final DictionaryService dictionaryService;

    public DictionaryController(DictionaryService dictionaryService) {
        this.dictionaryService = dictionaryService;
    }

    @GetMapping("/{typeCode}/items")
    public ResponseEntity<ApiResponse<DictionaryResponse>> get(
            @PathVariable
            @Size(min = 1, max = 64)
            @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_]*$", message = "must be a dictionary type code")
            String typeCode) {
        DictionaryResponse response = DictionaryResponse.from(dictionaryService.get(typeCode));
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
