package com.example.smartmall.admin.api;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record ReplaceUserRolesRequest(
        @NotEmpty
        @Size(max = 20)
        Set<@Pattern(regexp = "[A-Z][A-Z0-9_]{0,31}") String> roleCodes) {
}
