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
}
