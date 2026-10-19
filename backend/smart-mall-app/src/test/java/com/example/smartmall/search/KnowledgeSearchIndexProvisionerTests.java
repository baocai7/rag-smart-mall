package com.example.smartmall.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProperties;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.data.elasticsearch.core.document.Document;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;

class KnowledgeSearchIndexProvisionerTests {

    private final ElasticsearchOperations operations = mock(ElasticsearchOperations.class);
    private final IndexOperations indices = mock(IndexOperations.class);
    private final KnowledgeSearchIndexProvisioner provisioner = new KnowledgeSearchIndexProvisioner(
            operations, new DeploymentResourceProperties("test", "test", "test", "contract-test"),
            new KnowledgeSearchIndexProperties(1, 2, "standard"));

    @Test
    void rejectsExistingIncompatibleMappingWithoutMutatingIndexOrAlias() {
        when(operations.indexOps(any(IndexCoordinates.class))).thenReturn(indices);
        when(indices.exists()).thenReturn(true);
        when(indices.getMapping()).thenReturn(Map.of("dynamic", "strict", "properties", Map.of()));
        assertThrows(IllegalStateException.class, () -> provisioner.switchReadAlias("previous"));
        verify(indices, never()).create(anyMap(), any(Document.class));
        verify(indices, never()).putMapping(any(Document.class));
        verify(indices, never()).delete();
        verify(indices, never()).alias(any());
    }

    @Test
    void readsMappingAfterCreatingIndexAndRejectsUnexpectedMapping() {
        when(operations.indexOps(any(IndexCoordinates.class))).thenReturn(indices);
        when(indices.exists()).thenReturn(false);
        when(indices.create(anyMap(), any(Document.class))).thenReturn(true);
        when(indices.getMapping()).thenReturn(Map.of());
        assertThrows(IllegalStateException.class, provisioner::provision);
        verify(indices).getMapping();
        verify(indices, never()).delete();
    }

    @Test
    void createFailureStopsBeforeMappingRead() {
        when(operations.indexOps(any(IndexCoordinates.class))).thenReturn(indices);
        when(indices.exists()).thenReturn(false);
        when(indices.create(anyMap(), any(Document.class))).thenReturn(false);
        assertThrows(IllegalStateException.class, provisioner::provision);
        verify(indices, never()).getMapping();
        verify(indices, never()).alias(any());
    }

    @Test
    void compatibleExistingIndexDoesNotRecreateOrRewriteMapping() {
        when(operations.indexOps(any(IndexCoordinates.class))).thenReturn(indices);
        when(indices.exists()).thenReturn(false, true);
        when(indices.create(anyMap(), any(Document.class))).thenAnswer(invocation -> {
            Document mapping = invocation.getArgument(1);
            when(indices.getMapping()).thenReturn(mapping);
            return true;
        });
        assertEquals(provisioner.provision(), provisioner.provision());
        verify(indices).create(anyMap(), any(Document.class));
        verify(indices, never()).putMapping(any(Document.class));
        verify(indices, never()).alias(any());
    }

    @Test
    void refusesToRemoveAnIndexOutsideItsNamespace() {
        when(operations.indexOps(any(IndexCoordinates.class))).thenReturn(indices);
        when(indices.exists()).thenReturn(true);
        when(indices.getMapping()).thenReturn(Map.of("dynamic", "strict", "properties", Map.of(
                "chunkId", Map.of("type", "keyword"), "sourceId", Map.of("type", "keyword"),
                "versionId", Map.of("type", "keyword"), "productId", Map.of("type", "keyword"),
                "contentHash", Map.of("type", "keyword"), "pageFrom", Map.of("type", "integer"),
                "pageTo", Map.of("type", "integer"), "content", Map.of("type", "text", "analyzer", "standard"),
                "embedding", Map.of("type", "dense_vector", "dims", 2, "index", true,
                        "similarity", "cosine", "index_options", Map.of("type", "hnsw", "m", 16,
                                "ef_construction", 100)))));
        assertThrows(IllegalArgumentException.class,
                () -> provisioner.switchReadAlias("unrelated_index"));
        verify(indices, never()).alias(any());
    }

    @Test
    void documentJobCannotReplaceAnExistingAliasGeneration() {
        when(operations.indexOps(any(IndexCoordinates.class))).thenReturn(indices);
        when(indices.getAliases("contract-test_knowledge_active"))
                .thenReturn(Map.of("contract-test_knowledge_chunk_v2", java.util.Set.of()));
        assertThrows(IllegalStateException.class,
                () -> provisioner.ensureReadAlias("contract-test_knowledge_chunk_v1"));
        verify(indices, never()).alias(any());
        verify(indices, never()).delete();
    }

    @Test
    void existingCorrectAliasIsIdempotentWithoutMutations() {
        when(operations.indexOps(any(IndexCoordinates.class))).thenReturn(indices);
        when(indices.getAliases("contract-test_knowledge_active"))
                .thenReturn(Map.of("contract-test_knowledge_chunk_v1", java.util.Set.of()));
        assertEquals(provisioner.configuredContract(),
                provisioner.ensureReadAlias("contract-test_knowledge_chunk_v1"));
        verify(indices, never()).alias(any());
    }
}
