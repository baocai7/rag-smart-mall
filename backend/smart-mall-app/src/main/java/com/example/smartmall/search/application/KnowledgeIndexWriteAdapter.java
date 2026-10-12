package com.example.smartmall.search.application;

import com.example.smartmall.search.domain.KnowledgeIndexDocument;
import com.example.smartmall.shared.indexing.KnowledgeIndexWritePort;
import com.example.smartmall.shared.indexing.KnowledgeIndexWriteRequest;
import com.example.smartmall.shared.indexing.KnowledgeIndexWriteResult;
import java.util.List;
import org.springframework.stereotype.Service;

/** Adapts the neutral worker port to the search module's ES document contract. */
@Service
public class KnowledgeIndexWriteAdapter implements KnowledgeIndexWritePort {

    private final KnowledgeIndexingService indexingService;

    public KnowledgeIndexWriteAdapter(KnowledgeIndexingService indexingService) {
        this.indexingService = indexingService;
    }

    @Override
    public KnowledgeIndexWriteResult writeAndVerifyKnowledge(List<KnowledgeIndexWriteRequest> requests) {
        List<KnowledgeIndexDocument> documents = requests.stream()
                .map(request -> new KnowledgeIndexDocument(request.sourceId(), request.versionId(),
                        request.productId(), request.chunkNo(), request.pageFrom(), request.pageTo(),
                        request.contentHash(), request.content(), request.embedding()))
                .toList();
        KnowledgeIndexingService.VerifiedWrite result = indexingService.writeAndVerify(documents);
        return new KnowledgeIndexWriteResult(result.physicalIndex(), result.versionId(), result.chunkCount());
    }
}
