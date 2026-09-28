package com.example.smartmall.file.api;

import com.example.smartmall.file.application.ProductMediaUploadService.UploadedProductMedia;

public record ProductMediaUploadResponse(
        String fileId,
        String originalName,
        String contentType,
        long sizeBytes,
        String sha256,
        String status) {

    public static ProductMediaUploadResponse from(UploadedProductMedia media) {
        return new ProductMediaUploadResponse(
                Long.toUnsignedString(media.fileId()),
                media.originalName(),
                media.contentType(),
                media.sizeBytes(),
                media.sha256(),
                media.status());
    }
}
