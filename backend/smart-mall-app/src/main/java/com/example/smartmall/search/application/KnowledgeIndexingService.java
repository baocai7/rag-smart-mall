package com.example.smartmall.search.application;

import com.example.smartmall.search.domain.KnowledgeIndexDocument;
import com.example.smartmall.search.domain.KnowledgeIndexSnapshot;
import com.example.smartmall.search.domain.KnowledgeIndexStore;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
import java.util.List;
import org.springframework.stereotype.Service;

/** Internal indexing boundary. Verification is mandatory; publishing is a separate workflow. */
@Service
public class KnowledgeIndexingService {

    private final KnowledgeSearchIndexProvisioner provisioner;
    private final KnowledgeIndexStore store;

    public KnowledgeIndexingService(KnowledgeSearchIndexProvisioner provisioner, KnowledgeIndexStore store) {
        this.provisioner = provisioner;
        this.store = store;
    }

    public VerifiedWrite writeAndVerify(List<KnowledgeIndexDocument> documents) {
        var snapshot = new KnowledgeIndexSnapshot(documents);
        var configured = provisioner.configuredContract();
        if (snapshot.documents().stream().anyMatch(document ->
                document.embedding().size() != configured.embeddingDimensions())) {
            throw new IllegalArgumentException("Knowledge snapshot vector dimension differs from the index contract.");
        }
        var contract = provisioner.provision();
        store.write(contract, snapshot);
        store.verify(contract, snapshot);
        return new VerifiedWrite(contract.physicalIndexName(), snapshot.versionId(), documents.size());
    }

    public record VerifiedWrite(String physicalIndex, String versionId, int chunkCount) { }
}
