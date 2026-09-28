package com.example.smartmall.catalog.application;

public record ReplaceProductMediaCommand(
        String mediaType,
        boolean main,
        int sortOrder,
        String altText,
        long expectedProductVersion,
        long actorUserId) {
}
