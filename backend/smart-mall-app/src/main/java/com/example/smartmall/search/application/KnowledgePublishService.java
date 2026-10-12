package com.example.smartmall.search.application;

import com.example.smartmall.search.domain.KnowledgeIndexSnapshot;
import com.example.smartmall.search.domain.KnowledgeIndexStore;
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
import org.springframework.stereotype.Service;

/** Publish gate: read-back verification must pass immediately before alias switching. */
@Service
public class KnowledgePublishService {

    private final KnowledgeSearchIndexProvisioner provisioner;
    private final KnowledgeIndexStore store;

    public KnowledgePublishService(KnowledgeSearchIndexProvisioner provisioner, KnowledgeIndexStore store) {
        this.provisioner = provisioner;
        this.store = store;
    }

    public PublishedKnowledge publishVerified(KnowledgeSearchIndexContract contract,
            KnowledgeIndexSnapshot snapshot, String previousPhysicalIndex) {
        if (contract == null || snapshot == null) {
            throw new IllegalArgumentException("Knowledge publish contract and snapshot are required.");
        }
        if (!contract.equals(provisioner.configuredContract())) {
            throw new IllegalArgumentException("Knowledge publish contract is not the configured contract.");
        }
        store.verify(contract, snapshot);
        var switched = provisioner.switchReadAlias(previousPhysicalIndex);
        return new PublishedKnowledge(switched.readAlias(), switched.physicalIndexName(), snapshot.versionId(),
                snapshot.documents().size());
    }

    public record PublishedKnowledge(String readAlias, String physicalIndex, String versionId, int chunkCount) { }
}
