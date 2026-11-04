package com.example.smartmall.rag.application;

import com.example.smartmall.catalog.application.GuideProductCard;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.shared.model.RagRetrievalPolicy;
import com.example.smartmall.shared.model.RagRetrievalPolicyProvider;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.CancellationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** At most three product-scoped retrievals. Reasons are exact excerpts, never generated suitability claims. */
@Service
public class GuideRecommendationEvidenceService {
    private final RagKnowledgeRetrievalPort retrieval;
    private final RagRetrievalPolicyProvider policies;
    public GuideRecommendationEvidenceService(RagKnowledgeRetrievalPort retrieval){this(retrieval,RagRetrievalPolicy::defaults);}
    @org.springframework.beans.factory.annotation.Autowired
    public GuideRecommendationEvidenceService(RagKnowledgeRetrievalPort retrieval,RagRetrievalPolicyProvider policies){this.retrieval=retrieval;this.policies=policies;}

    @Transactional(propagation=Propagation.NEVER)
    public Result explain(List<GuideProductCard> cards,Runnable checkCurrent){
        if(cards==null || cards.size()>3 || checkCurrent==null)throw new IllegalArgumentException("Invalid guide evidence request.");
        var policy=Objects.requireNonNull(policies.current(),"retrieval policy");
        var products=new ArrayList<GuidePlanSnapshot.Product>();var candidates=new ArrayList<RagRetrievalCandidate>();
        var citations=new ArrayList<CitationSnapshot>();
        for(var card:cards){
            checkCurrent.run();
            var publicCard=card.product();
            var snapshot=new GuidePlanSnapshot.Card(publicCard.id(),publicCard.title(),publicCard.brand(),publicCard.cover(),
                    publicCard.categoryId(),publicCard.categoryName(),publicCard.subtitle(),publicCard.defaultSkuId());
            if(citations.size()>=policy.citations().maxCitations()){
                products.add(new GuidePlanSnapshot.Product(snapshot,card.matchingPrice(),unavailable("CITATION_LIMIT_REACHED")));
                continue;
            }
            GuidePlanSnapshot.Recommendation recommendation;
            try {
                // Product title is a bounded retrieval query. No hidden preferences or arbitrary model instructions are injected.
                var result=retrieval.retrieve(publicCard.title(),publicCard.id(),policy);
                checkCurrent.run();
                var selected=result.decision().type()==RagKnowledgeRetrievalPort.DecisionType.ALLOW
                        ?result.decision().selected().stream().filter(c->publicCard.id().equals(c.productId())).findFirst():Optional.<RagKnowledgeRetrievalPort.Candidate>empty();
                if(selected.isEmpty())recommendation=unavailable("NO_PRODUCT_EVIDENCE");
                else {
                    var evidence=selected.get();validate(evidence,policy.retrieval().minimumScore());
                    int ordinal=citations.size()+1;
                    var hit=new RetrievalHitSnapshot("RRF",ordinal,id(evidence.chunkId()),id(evidence.sourceId()),id(evidence.versionId()),
                            id(evidence.productId()),evidence.score(),false,evidence.pageFrom(),evidence.contentHash(),"{\"usage\":\"EXTRACTIVE_GUIDE\"}");
                    candidates.add(new RagRetrievalCandidate(hit,evidence.content(),evidence.sourceTitle(),evidence.sourceVersion()));
                    citations.add(new CitationSnapshot(hit.sourceId(),hit.knowledgeVersionId(),hit.chunkId(),hit.productId(),ordinal,
                            hit.pageNo(),evidence.sourceTitle(),evidence.sourceVersion(),evidence.quote()));
                    recommendation=new GuidePlanSnapshot.Recommendation("AVAILABLE","EXACT_PRODUCT_QUOTE",evidence.quote(),ordinal);
                }
            } catch(CancellationException ex){throw ex;}
            catch(IllegalArgumentException ex){recommendation=unavailable("INVALID_EVIDENCE");}
            catch(RuntimeException ex){
                if(Thread.currentThread().isInterrupted())throw new CancellationException("Guide evidence cancelled.");
                recommendation=unavailable("RETRIEVAL_UNAVAILABLE");
            }
            products.add(new GuidePlanSnapshot.Product(snapshot,card.matchingPrice(),recommendation));
        }
        checkCurrent.run();return new Result(products,candidates,citations);
    }
    private static GuidePlanSnapshot.Recommendation unavailable(String reason){return new GuidePlanSnapshot.Recommendation("UNAVAILABLE",reason,null,null);}
    private static long id(String value){
        if(value==null || !value.matches("[1-9][0-9]{0,18}"))throw new IllegalArgumentException("Invalid evidence ID.");
        return Long.parseLong(value);
    }
    private static void validate(RagKnowledgeRetrievalPort.Candidate c,double minimumScore){
        id(c.sourceId());id(c.versionId());id(c.chunkId());id(c.productId());
        if(!c.activeAndVerified() || !Double.isFinite(c.score()) || c.score()<minimumScore || c.score()>1
                || !safe(c.content(),32000) || !safe(c.quote(),500) || !c.content().contains(c.quote()) || !safe(c.sourceTitle(),255)
                || c.sourceVersion()==null || c.sourceVersion()<1 || (c.pageFrom()==null)!=(c.pageTo()==null)
                || c.pageFrom()!=null && (c.pageFrom()<1 || c.pageTo()<c.pageFrom()))throw new IllegalArgumentException("Invalid evidence.");
        try {
            String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(c.content().getBytes(StandardCharsets.UTF_8)));
            if(!hash.equals(c.contentHash()))throw new IllegalArgumentException("Invalid evidence hash.");
        }catch(java.security.NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}
    }
    private static boolean safe(String s,int max){return s!=null && !s.isBlank() && s.length()<=max && s.chars().noneMatch(Character::isISOControl);}
    public record Result(List<GuidePlanSnapshot.Product> products,List<RagRetrievalCandidate> candidates,List<CitationSnapshot> citations){
        public Result{products=List.copyOf(products);candidates=List.copyOf(candidates);citations=List.copyOf(citations);}
    }
}
