package com.example.smartmall.integration;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.example.smartmall.search.application.ProductCleanupExecutor;
import com.example.smartmall.search.application.ProductPublicationExecutor;
import com.example.smartmall.search.application.ProductRebuildExecutor;
import com.example.smartmall.search.infrastructure.ElasticsearchProductIndexInventory;
import com.example.smartmall.search.infrastructure.ElasticsearchProductIndexRemoval;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/** Shared surface for repair workflow HTTP IT and its actor-final-authority twin. */
interface ProductRepairWorkflowHost {
    ObjectMapper mapper();
    AtomicInteger embeddings();
    String ns();
    String basePath();
    String cleanupPath();
    JdbcTemplate jdbc();
    ElasticsearchClient es();
    ModelCallBudgetStatusPort budget();
    ApplicationContext context();
    ProductSearchIndexProvisioner productIndexes();
    ElasticsearchProductIndexInventory indexInventory();
    ProductCleanupExecutor cleanupExecutor();
    ElasticsearchProductIndexRemoval cleanupRemoval();
    ProductRebuildExecutor rebuildExecutor();
    ProductPublicationExecutor publicationExecutor();
    void aliasIs(int generation) throws Exception;
    void await(String name, BooleanSupplier condition) throws Exception;
    HttpResponse<String> call(String name, String method, String path, String token, String cookie, Object body, int status) throws Exception;
    HttpResponse<String> raw(String name, String method, String path, String token, String body, int status) throws Exception;
    JsonNode json(String name, String method, String path, String token, String cookie, Object body, int status) throws Exception;
    JsonNode data(HttpResponse<String> response) throws Exception;
    String status(String id);
    Map<String, Object> publication(JsonNode job);
    void overwrite(int generation, String id, long version, Map<String, Object> payload) throws Exception;
    String deploymentNamespace();
    long adminUserId();
    long operatorUserId();
    void revokeMaintenance();
    void restoreMaintenance();
}
