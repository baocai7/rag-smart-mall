package com.example.smartmall.rag.domain;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** All methods run under the current session ownership row lock. */
public interface GuideTurnCommitRepository {
    Optional<GuideTurnCommit> find(long sessionId, byte[] ownerHash, String requestId);
    List<GuideTurnCommit> pending(long sessionId, byte[] ownerHash);
    void insert(GuideTurnCommit commit, byte[] ownerHash, LocalDateTime now);
    void projected(long id, GuideTurnCommit.ProjectionStatus status, LocalDateTime now);
}
