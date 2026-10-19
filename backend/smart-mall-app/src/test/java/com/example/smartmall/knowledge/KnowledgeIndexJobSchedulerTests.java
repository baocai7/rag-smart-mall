package com.example.smartmall.knowledge;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.example.smartmall.knowledge.application.*;
import com.example.smartmall.knowledge.domain.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class KnowledgeIndexJobSchedulerTests {
    @Test
    void claimsOneAtATimeWithUniqueOwnersAndHonorsPollBound() {
        var leases = mock(KnowledgeIndexJobWorkerService.class);
        var executor = mock(KnowledgeIndexJobExecutor.class);
        var claim = new KnowledgeIndexJobClaim(1, "job", 2, KnowledgeIndexStage.SPLIT, 0, LocalDateTime.now());
        when(leases.claim(anyString(), eq(1))).thenReturn(List.of(claim));
        var properties = new KnowledgeIndexWorkerProperties(true, 2, 5000, 0, 20000, Duration.ofMinutes(10));
        new KnowledgeIndexJobScheduler(leases, executor, properties).poll();
        var owners = ArgumentCaptor.forClass(String.class);
        verify(leases, times(2)).claim(owners.capture(), eq(1));
        assertEquals(2, new HashSet<>(owners.getAllValues()).size());
        for (String owner : owners.getAllValues()) verify(executor).execute(claim, owner);
    }

    @Test
    void emptyQueueDoesNotBusyLoop() {
        var leases = mock(KnowledgeIndexJobWorkerService.class);
        var executor = mock(KnowledgeIndexJobExecutor.class);
        when(leases.claim(anyString(), eq(1))).thenReturn(List.of());
        new KnowledgeIndexJobScheduler(leases, executor, new KnowledgeIndexWorkerProperties()).poll();
        verify(leases, times(1)).claim(anyString(), eq(1));
        verifyNoInteractions(executor);
    }

    @Test
    void settingsRejectUnsafeHeartbeatAndUnboundedWork() {
        assertThrows(IllegalArgumentException.class, () -> new KnowledgeIndexWorkerProperties(
                true, 1, 5000, 0, 60000, Duration.ofMinutes(10)));
        assertThrows(IllegalArgumentException.class, () -> new KnowledgeIndexWorkerProperties(
                true, 1000, 5000, 0, 20000, Duration.ofMinutes(10)));
    }
}
