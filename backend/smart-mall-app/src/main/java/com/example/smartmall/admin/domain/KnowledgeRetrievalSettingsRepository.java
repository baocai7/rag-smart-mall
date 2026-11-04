package com.example.smartmall.admin.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface KnowledgeRetrievalSettingsRepository {
    boolean mayManage(long actorId);
    Optional<Version> active();
    List<LegacyValue> legacy();
    List<Version> history();
    boolean retire(int expectedVersion);
    int nextVersion();
    Version insert(int version, String valueJson, long actorId);
    void audit(long actorId, String traceId, long targetId, String beforeJson, String afterJson);

    record Version(long id, int version, String valueJson, boolean sensitive, String status,
            Instant effectiveAt) { }
    record LegacyValue(String key,int version,String valueJson,boolean sensitive,String status,Instant effectiveAt) { }
}
