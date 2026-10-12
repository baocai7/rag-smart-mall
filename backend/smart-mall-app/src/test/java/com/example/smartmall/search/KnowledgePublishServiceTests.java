package com.example.smartmall.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.search.application.KnowledgePublishService;
import com.example.smartmall.search.domain.KnowledgeIndexDocument;
import com.example.smartmall.search.domain.KnowledgeIndexSnapshot;
import com.example.smartmall.search.domain.KnowledgeIndexStore;
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
import java.util.List;
import org.junit.jupiter.api.Test;

class KnowledgePublishServiceTests {

    private final KnowledgeSearchIndexProvisioner provisioner = mock(KnowledgeSearchIndexProvisioner.class);
    private final KnowledgeIndexStore store = mock(KnowledgeIndexStore.class);
    private final KnowledgePublishService service = new KnowledgePublishService(provisioner, store);
    private final KnowledgeSearchIndexContract contract =
            new KnowledgeSearchIndexContract("test", 1, 2, "standard");
    private final KnowledgeIndexSnapshot snapshot = new KnowledgeIndexSnapshot(List.of(document()));

    @Test
    void verifiesImmediatelyBeforeSwitchingAlias() {
        when(provisioner.configuredContract()).thenReturn(contract);
        when(provisioner.switchReadAlias("test_knowledge_chunk_v0" )).thenReturn(contract);
        var published = service.publishVerified(contract, snapshot, "test_knowledge_chunk_v0");
        assertEquals(contract.readAlias(), published.readAlias());
        var order = inOrder(store, provisioner);
        order.verify(store).verify(contract, snapshot);
        order.verify(provisioner).switchReadAlias("test_knowledge_chunk_v0");
    }

    @Test
    void verificationFailureCannotSwitchAlias() {
        when(provisioner.configuredContract()).thenReturn(contract);
        doThrow(new IllegalStateException("verification failed")).when(store).verify(any(), any());
        assertThrows(IllegalStateException.class,
                () -> service.publishVerified(contract, snapshot, "test_knowledge_chunk_v0"));
        verify(provisioner, never()).switchReadAlias(any());
    }

    @Test
    void contractMismatchCannotVerifyOrSwitch() {
        when(provisioner.configuredContract()).thenReturn(
                new KnowledgeSearchIndexContract("test", 2, 2, "standard"));
        assertThrows(IllegalArgumentException.class,
                () -> service.publishVerified(contract, snapshot, null));
        verifyNoInteractionsForStore();
    }

    @Test
    void nullPublishInputIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.publishVerified(null, snapshot, null));
        assertThrows(IllegalArgumentException.class, () -> service.publishVerified(contract, null, null));
    }

    private void verifyNoInteractionsForStore() { verify(store, never()).verify(any(), any()); }

    private KnowledgeIndexDocument document() {
        String content = "商品发布前核验";
        return new KnowledgeIndexDocument("1", "2", null, 1, null, null,
                KnowledgeIndexDocument.sha256(content), content, List.of(0.1, 0.2));
    }
}
