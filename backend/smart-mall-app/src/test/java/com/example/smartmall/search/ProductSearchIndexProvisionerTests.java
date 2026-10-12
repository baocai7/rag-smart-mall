package com.example.smartmall.search;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProperties;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.data.elasticsearch.core.document.Document;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;

class ProductSearchIndexProvisionerTests {

    private final ElasticsearchOperations operations = mock(ElasticsearchOperations.class);
    private final IndexOperations indices = mock(IndexOperations.class);
    private final ProductSearchIndexProvisioner provisioner = new ProductSearchIndexProvisioner(
            operations, new DeploymentResourceProperties("test", "test", "test", "contract-test"),
            new ProductSearchIndexProperties(1, 2, "ik_smart"));

    @Test
    void refusesProvisioningUntilEmbeddingDimensionIsLocked() {
        var unconfigured = new ProductSearchIndexProvisioner(operations,
                new DeploymentResourceProperties("test", "test", "test", "contract-test"),
                new ProductSearchIndexProperties(1, null, "ik_smart"));
        assertThrows(IllegalStateException.class, unconfigured::provision);
        verify(operations, never()).indexOps(any(IndexCoordinates.class));
    }

    @Test
    void rejectsExistingIncompatibleMappingWithoutMutatingIt() {
        when(operations.indexOps(any(IndexCoordinates.class))).thenReturn(indices);
        when(indices.exists()).thenReturn(true);
        when(indices.getMapping()).thenReturn(Map.of("dynamic", "strict", "properties", Map.of()));
        assertThrows(IllegalStateException.class, provisioner::provision);
        verify(indices, never()).create(anyMap(), any(Document.class));
        verify(indices, never()).putMapping(any(Document.class));
        verify(indices, never()).alias(any());
    }

    @Test
    void refusesPreviousIndexOutsideProductNamespace() {
        when(operations.indexOps(any(IndexCoordinates.class))).thenReturn(indices);
        when(indices.exists()).thenReturn(false);
        when(indices.create(anyMap(), any(Document.class))).thenAnswer(invocation -> {
            when(indices.getMapping()).thenReturn(invocation.getArgument(1));
            return true;
        });
        assertThrows(IllegalArgumentException.class, () -> provisioner.switchReadAlias("knowledge_chunk_v2"));
        verify(indices, never()).alias(any());
    }
}
