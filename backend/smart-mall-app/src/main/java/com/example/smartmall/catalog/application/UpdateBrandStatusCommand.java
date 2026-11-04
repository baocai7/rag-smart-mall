package com.example.smartmall.catalog.application;

public record UpdateBrandStatusCommand(boolean enabled, Long expectedVersion, long actorUserId) {
}
