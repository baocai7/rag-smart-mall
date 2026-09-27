package com.example.smartmall.file.domain;

import java.util.Optional;

public interface FileObjectRepository {

    Optional<PublicFileObject> findPublicProductMedia(long fileId);

    Optional<PublicFileObject> findManagedProductMedia(long fileId);
}
