package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.domain.*;
import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class AnswerCitationPolicyTests {
    List<KnowledgeEvidenceService.Candidate> candidates(){return IntStream.rangeClosed(1,12).mapToObj(n->new KnowledgeEvidenceService.Candidate("1","2","2:"+n,1,1,"a".repeat(64),"Synthetic "+n,.99-n*.005,true,n)).toList();}
    @Test void tenEvidenceAndPromptEntriesAreSupportedButElevenIsRejected(){
        var result=new KnowledgeEvidenceService().evaluate(candidates(),1,.72,10,500);assertThat(result.selected()).hasSize(10);
        var promptCandidates=result.selected().stream().map(c->new EvidencePolicy.Candidate(c.sourceId(),c.versionId(),c.chunkId(),c.pageFrom(),c.pageTo(),c.contentHash(),c.quote(),c.score(),c.activeAndVerified())).toList();
        assertThat(new RagPromptAssembler().assemble("Synthetic question",promptCandidates,List.of(),null).evidenceCount()).isEqualTo(10);
        assertThatThrownBy(()->new KnowledgeEvidenceService().evaluate(candidates(),1,.72,11,500)).isInstanceOf(IllegalArgumentException.class);
        var eleven=new ArrayList<>(promptCandidates);eleven.add(promptCandidates.getFirst());assertThatThrownBy(()->new RagPromptAssembler().assemble("Synthetic",eleven,List.of(),null)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void windowIsCappedBeforeThresholdAndStrongLowerRankCannotDisplaceIt(){
        var original=candidates();var window=new ArrayList<>(original);var first=original.getFirst();window.set(0,new KnowledgeEvidenceService.Candidate(first.sourceId(),first.versionId(),first.chunkId(),1,1,first.contentHash(),first.quote(),.71,true,1));
        var result=new KnowledgeEvidenceService().evaluate(window,1,.72,1,500);assertThat(result.type()).isEqualTo(KnowledgeEvidenceService.DecisionType.CLARIFY);assertThat(result.selected()).isEmpty();
    }
    @Test void aLargerEvidenceCeilingDoesNotRelaxTheTotalPromptBudget(){
        var quotes=candidates().subList(0,10).stream().map(c->new EvidencePolicy.Candidate(c.sourceId(),c.versionId(),c.chunkId(),1,1,c.contentHash(),"x".repeat(500),.9,true)).toList();
        var large=new RagPromptVersion(1L,RagPromptVersion.SHOPPING_RAG_TEMPLATE,1,"x".repeat(12000));
        assertThatThrownBy(()->new RagPromptAssembler().assemble("x".repeat(4000),quotes,List.of(),"x".repeat(2000),large)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("budget");
    }
}
