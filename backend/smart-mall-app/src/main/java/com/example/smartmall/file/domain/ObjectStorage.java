package com.example.smartmall.file.domain;

import java.io.InputStream;
import java.nio.file.Path;

public interface ObjectStorage {

    void put(String bucket, String objectKey, Path source, String contentType);

    /** The caller owns and must close the returned stream. */
    InputStream get(String bucket, String objectKey);

    void delete(String bucket, String objectKey);
}
