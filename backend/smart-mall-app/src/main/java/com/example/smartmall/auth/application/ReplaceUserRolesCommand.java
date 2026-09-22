package com.example.smartmall.auth.application;

import java.util.Set;

public record ReplaceUserRolesCommand(
        long targetUserId,
        Set<String> roleCodes,
        long actorUserId,
        Set<String> actorRoles) {

    public ReplaceUserRolesCommand {
        roleCodes = Set.copyOf(roleCodes);
        actorRoles = Set.copyOf(actorRoles);
    }
}
