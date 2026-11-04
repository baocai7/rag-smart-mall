package com.example.smartmall.file.domain;

/** Only object presence; never returns private URLs or contents. */
public interface PrivateObjectPresence {
    boolean exists(String bucket,String objectKey);
}
