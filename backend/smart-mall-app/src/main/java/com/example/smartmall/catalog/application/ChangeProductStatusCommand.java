package com.example.smartmall.catalog.application;

import java.util.Set;

public record ChangeProductStatusCommand(
        String targetStatus,
        long expectedVersion,
        long actorUserId,
        Set<String> actorRoles) {

    public ChangeProductStatusCommand {
        actorRoles = actorRoles == null ? Set.of() : Set.copyOf(actorRoles);
    }
}
