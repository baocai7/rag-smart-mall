package com.example.smartmall.catalog.application;

public record CreateProductMediaCommand(
        long fileId,
        String mediaType,
        boolean main,
        int sortOrder,
        String altText,
        long expectedProductVersion,
        long actorUserId) {
}
