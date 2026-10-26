package com.example.smartmall.file.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.List;

public interface FailedProductMediaRepository {
    long countOwnedFailed(long creatorId,String bucket);
    List<FailedSummary> findOwnedFailed(long creatorId,String bucket,int page,int size);
    record FailedSummary(long id,Instant createdAt,long sizeBytes,String contentType){}
    boolean canManageCatalog(long actorId);
    Optional<String> findOwnedKey(long fileId,long creatorId,String bucket);
    Optional<Candidate> lock(long fileId, long creatorId, String bucket);
    boolean hasReferences(long fileId, String objectKey);
    boolean markDeleted(Candidate candidate);

    record Candidate(long id,long creatorId,String bucket,String objectKey,String status,
                     Instant createdAt,boolean deleted) {}
}
