package com.example.smartmall.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.search.application.KnowledgeIndexingService;
import com.example.smartmall.search.domain.KnowledgeIndexDocument;
import com.example.smartmall.search.domain.KnowledgeIndexStore;
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
import java.util.List;
import org.junit.jupiter.api.Test;

class KnowledgeIndexingServiceTests {

    private final KnowledgeSearchIndexProvisioner provisioner = mock(KnowledgeSearchIndexProvisioner.class);
    private final KnowledgeIndexStore store = mock(KnowledgeIndexStore.class);
    private final KnowledgeIndexingService service = new KnowledgeIndexingService(provisioner, store);
    private final KnowledgeSearchIndexContract contract =
            new KnowledgeSearchIndexContract("test", 1, 2, "standard");

    @Test
    void verifiesOnlyAfterSuccessfulWriteAndNeverPublishes() {
        when(provisioner.configuredContract()).thenReturn(contract);
        when(provisioner.provision()).thenReturn(contract);
        assertEquals(1, service.writeAndVerify(List.of(document(1, "2", List.of(0.1, 0.2)))).chunkCount());
        var order = inOrder(store);
        order.verify(store).write(any(), any());
        order.verify(store).verify(any(), any());
        verify(provisioner, never()).switchReadAlias(any());
    }

    @Test
    void writeFailurePreventsVerificationAndReceipt() {
        when(provisioner.configuredContract()).thenReturn(contract);
        when(provisioner.provision()).thenReturn(contract);
        doThrow(new IllegalStateException("write failed")).when(store).write(any(), any());
        assertThrows(IllegalStateException.class,
                () -> service.writeAndVerify(List.of(document(1, "2", List.of(0.1, 0.2)))));
        verify(store, never()).verify(any(), any());
    }

    @Test
    void verificationFailurePreventsReceipt() {
        when(provisioner.configuredContract()).thenReturn(contract);
        when(provisioner.provision()).thenReturn(contract);
        doThrow(new IllegalStateException("verification failed")).when(store).verify(any(), any());
        assertThrows(IllegalStateException.class,
                () -> service.writeAndVerify(List.of(document(1, "2", List.of(0.1, 0.2)))));
        verify(provisioner, never()).switchReadAlias(any());
    }

    @Test
    void dimensionMismatchStopsBeforeProvisioningOrWrite() {
        when(provisioner.configuredContract()).thenReturn(contract);
        assertThrows(IllegalArgumentException.class,
                () -> service.writeAndVerify(List.of(document(1, "2", List.of(0.1)))));
        verify(provisioner, never()).provision();
        verifyNoInteractions(store);
    }

    @Test
    void duplicateOrMixedChunksStopBeforeIndexAccess() {
        var first = document(1, "2", List.of(0.1, 0.2));
        assertThrows(IllegalArgumentException.class, () -> service.writeAndVerify(List.of(first, first)));
        assertThrows(IllegalArgumentException.class,
                () -> service.writeAndVerify(List.of(first, document(2, "3", List.of(0.1, 0.2)))));
        assertThrows(IllegalArgumentException.class,
                () -> service.writeAndVerify(List.of(document(2, "2", List.of(0.1, 0.2)))));
        verifyNoInteractions(provisioner, store);
    }

    @Test
    void invalidContentHashPagesAndVectorsAreRejectedBeforeWrite() {
        String content = "商品说明";
        assertThrows(IllegalArgumentException.class, () -> new KnowledgeIndexDocument("1", "2", null,
                1, 2, 1, KnowledgeIndexDocument.sha256(content), content, List.of(0.1, 0.2)));
        assertThrows(IllegalArgumentException.class, () -> new KnowledgeIndexDocument("1", "2", null,
                1, null, null, "incorrect", content, List.of(0.1, 0.2)));
        assertThrows(IllegalArgumentException.class, () -> document(1, "2", List.of(Double.NaN)));
        assertThrows(IllegalArgumentException.class, () -> document(1, "2", List.of(0.0, 0.0)));
        verifyNoInteractions(provisioner, store);
    }

    private KnowledgeIndexDocument document(int number, String versionId, List<Double> vector) {
        String content = "商品说明 " + number;
        return new KnowledgeIndexDocument("1", versionId, null, number, null, null,
                KnowledgeIndexDocument.sha256(content), content, vector);
    }
}
