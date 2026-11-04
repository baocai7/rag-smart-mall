package com.example.smartmall.ai.domain;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PromptManagementRepository {
    boolean mayManage(long actorId);
    List<ModelProfile> findModelProfiles(String capability, String status);
    List<PromptTemplateSummary> findTemplates(String status);
    List<PromptVersion> findVersions(String templateCode, String status);
    Optional<PromptVersion> findVersion(long versionId);
    PromptVersion createDraft(long templateId, long versionId, int versionNo, String content,
            String contentHash, String variablesSchema, long actorId, LocalDateTime now,
            String traceId, String actorRole);
    PromptVersion activate(long versionId, long actorId, LocalDateTime now,
            String traceId, String actorRole);
}
