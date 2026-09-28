package com.example.smartmall.file.domain;

import java.nio.file.Path;

public interface ObjectStorage {

    void put(String bucket, String objectKey, Path source, String contentType);

    void delete(String bucket, String objectKey);
}
