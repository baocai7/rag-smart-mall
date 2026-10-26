package com.example.smartmall.mcp.application;

import com.example.smartmall.mcp.domain.McpToolRegistryEntry;
import com.example.smartmall.mcp.domain.McpToolRegistryRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class McpToolRegistryService {
    private final McpToolRegistryRepository repository;

    public McpToolRegistryService(McpToolRegistryRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<Tool> list(String roleCode) {
        String role = normalizeRole(roleCode);
        Map<Long, Tool> tools = new LinkedHashMap<>();
        for (McpToolRegistryEntry row : repository.findActive(role)) {
            tools.compute(row.id(), (id, current) -> current == null
                    ? Tool.from(row)
                    : current.withRole(row.roleCode()));
        }
        return List.copyOf(tools.values());
    }

    private String normalizeRole(String value) {
        if (value == null || value.isBlank()) return null;
        String role = value.strip().toUpperCase(Locale.ROOT);
        if (!role.matches("[A-Z][A-Z0-9_]{0,63}")) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "roleCode must contain 1-64 uppercase letters, digits or underscores.");
        }
        return role;
    }

    public record Tool(long id, String toolCode, String name, String description,
            boolean readonly, String toolStatus, int versionNo, String inputSchema,
            String outputSchema, String endpointCode, int timeoutMs, int retryLimit,
            int concurrencyLimit, int cacheTtlSeconds, String redactionRulesJson,
            List<String> roleCodes) {
        static Tool from(McpToolRegistryEntry row) {
            return new Tool(row.id(), row.toolCode(), row.name(), row.description(), row.readonly(),
                    row.toolStatus(), row.versionNo(), row.inputSchema(), row.outputSchema(),
                    row.endpointCode(), row.timeoutMs(), row.retryLimit(), row.concurrencyLimit(),
                    row.cacheTtlSeconds(), row.redactionRulesJson(),
                    row.roleCode() == null ? List.of() : List.of(row.roleCode()));
        }

        Tool withRole(String role) {
            if (role == null || roleCodes.contains(role)) return this;
            return new Tool(id, toolCode, name, description, readonly, toolStatus, versionNo,
                    inputSchema, outputSchema, endpointCode, timeoutMs, retryLimit,
                    concurrencyLimit, cacheTtlSeconds, redactionRulesJson,
                    java.util.stream.Stream.concat(roleCodes.stream(), java.util.stream.Stream.of(role))
                            .distinct().sorted().toList());
        }
    }
}
