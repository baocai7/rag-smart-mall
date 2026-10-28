package com.example.smartmall.admin.api;

import com.example.smartmall.admin.application.AssistantEntrySettingsService;
import com.example.smartmall.shared.api.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.model.AssistantEntryFlags;
import org.springframework.http.*;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

/** Public projection of entry switches only; it does not assert provider health. */
@RestController
@RequestMapping(ApiPaths.BASE+"/assistant/capabilities")
public class AssistantCapabilitiesController {
    private final AssistantEntrySettingsService service;
    public AssistantCapabilitiesController(AssistantEntrySettingsService service){this.service=service;}
    @GetMapping public ResponseEntity<ApiResponse<AssistantEntryFlags>> read(@RequestParam MultiValueMap<String,String> query){
        if(!query.isEmpty())throw new ApiException(ErrorCode.VALIDATION_FAILED,"Assistant capabilities do not accept query parameters.");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.capabilities()));
    }
}
