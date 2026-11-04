package com.example.smartmall.integration;

import com.example.smartmall.file.infrastructure.JdbcKnowledgeUploadCleanupRepository;
import com.example.smartmall.file.infrastructure.storage.MinioObjectStorage;
import com.example.smartmall.file.infrastructure.storage.MinioPrivateObjectPresence;
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.minio.MinioClient;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

/** Shared surface for knowledge upload registration HTTP IT and its actor-final-authority twin. */
interface KnowledgeUploadRegistrationHost {
    ObjectMapper mapper();
    String bucket();
    String access();
    String secret();
    String password();
    String registrationGate();
    String cleanupGate();
    JdbcTemplate jdbc();
    HttpClient http();
    URI uri(String path);
    MinioClient minio();
    ModelCallBudgetStatusPort budget();
    KnowledgeUploadTestClock cleanupClock();
    JdbcKnowledgeUploadCleanupRepository cleanups();
    MinioObjectStorage objects();
    MinioPrivateObjectPresence presence();
    PlatformTransactionManager transactions();
    String operator();
    String admin();
    String service();
    long source();
    long operatorUserId();
    int port();
    void revoke();
    void restore();
    int objectCount() throws Exception;
    int registrations();
    int receiptAudits();
}
