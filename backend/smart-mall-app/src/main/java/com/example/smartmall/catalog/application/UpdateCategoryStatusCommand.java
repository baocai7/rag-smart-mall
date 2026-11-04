package com.example.smartmall.catalog.application;

public record UpdateCategoryStatusCommand(boolean enabled, Long expectedVersion, long actorUserId) {
}
