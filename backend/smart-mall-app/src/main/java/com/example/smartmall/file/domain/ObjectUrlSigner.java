package com.example.smartmall.file.domain;

import java.net.URI;
import java.time.Duration;

public interface ObjectUrlSigner {

    URI signGet(String bucket, String objectKey, Duration validity);
}
