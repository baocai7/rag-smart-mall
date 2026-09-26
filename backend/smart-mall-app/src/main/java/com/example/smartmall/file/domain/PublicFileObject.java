package com.example.smartmall.file.domain;

public record PublicFileObject(
        long id,
        String bucket,
        String objectKey) {
}
