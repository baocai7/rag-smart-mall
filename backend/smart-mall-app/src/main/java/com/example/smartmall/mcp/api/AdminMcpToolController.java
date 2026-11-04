package com.example.smartmall.mcp.api;

import com.example.smartmall.mcp.application.McpToolRegistryService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.ADMIN + "/mcp")
@PreAuthorize("hasAuthority('config:manage')")
public class AdminMcpToolController {
    private final McpToolRegistryService service;

    public AdminMcpToolController(McpToolRegistryService service) {
        this.service = service;
    }

    @GetMapping("/tools")
    public ResponseEntity<ApiResponse<List<ToolResponse>>> tools(
            @RequestParam(required = false) String roleCode) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(service.list(roleCode).stream()
                .map(ToolResponse::from).toList()));
    }

    public record ToolResponse(String id, String toolCode, String name, String description,
            boolean readonly, String status, int versionNo, String inputSchema,
            String outputSchema, String endpointCode, int timeoutMs, int retryLimit,
            int concurrencyLimit, int cacheTtlSeconds, String redactionRulesJson,
            List<String> roleCodes) {
        static ToolResponse from(McpToolRegistryService.Tool tool) {
            return new ToolResponse(Long.toUnsignedString(tool.id()), tool.toolCode(), tool.name(),
                    tool.description(), tool.readonly(), tool.toolStatus(), tool.versionNo(),
                    tool.inputSchema(), tool.outputSchema(), tool.endpointCode(), tool.timeoutMs(),
                    tool.retryLimit(), tool.concurrencyLimit(), tool.cacheTtlSeconds(),
                    tool.redactionRulesJson(), tool.roleCodes());
        }
    }
}
