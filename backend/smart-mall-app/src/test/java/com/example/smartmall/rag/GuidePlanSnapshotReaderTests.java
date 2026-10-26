package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import static com.example.smartmall.test.GuidePlanHistoryFixtures.*;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.rag.api.RagMessageResponse;
import com.example.smartmall.rag.infrastructure.GuidePlanSnapshotReader;
import com.fasterxml.jackson.databind.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.Test;

class GuidePlanSnapshotReaderTests {
    final GuidePlanSnapshotReader reader=new GuidePlanSnapshotReader();final ObjectMapper json=new ObjectMapper();
    String encode(Object m){try{return json.writeValueAsString(m);}catch(Exception ex){throw new AssertionError(ex);}}
    void unavailable(String raw,String round){var p=reader.read(raw,round);assertThat(p.state()).isEqualTo("UNAVAILABLE");assertThat(p.snapshot()).isNull();}
    @Test void absentPlanIsDistinctFromUnavailableAndInvalidRound(){
        assertThat(reader.read(null,null).state()).isEqualTo("NONE");
        for(String raw:List.of("!","null","[]","{broken","x".repeat(16001)))unavailable(raw,"1");
        for(String round:List.of("0","6","1.0","\"1\""))unavailable(encode(candidates()),round);
        unavailable(encode(candidates()),null);
    }
    @Test void validCandidateSnapshotRetainsMoneyScaleAndImmutableLists(){
        var projection=reader.read(encode(candidates()),"1");assertThat(projection.state()).isEqualTo("AVAILABLE");
        var plan=projection.snapshot();assertThat(plan.products()).hasSize(1);assertThat(plan.products().getFirst().matchingPrice()).isEqualTo(new BigDecimal("100.00"));
        assertThat(plan.products().getFirst().product().defaultSkuId()).isEqualTo("9341012");
        assertThatThrownBy(()->plan.products().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
    @Test void validQuestionsAndFallbackAreBoundedAndDoNotPretendToBeCandidates(){
        var questions=reader.read(encode(clarify()),"2").snapshot();assertThat(questions.questions()).hasSize(1);assertThat(questions.products()).isEmpty();
        assertThat(reader.read(encode(fallback()),"3").snapshot().fallbackAction()).isEqualTo("ORDINARY_SEARCH");
    }
    @Test void unknownFieldsCoercionAndExtraJsonCannotLeakThroughProjection(){
        String original=encode(candidates());
        for(String raw:List.of(original.substring(0,original.length()-1)+",\"authorization\":\"synthetic-hidden\"}",original+" {}",
                original.replace("\"queryPerformed\":true","\"queryPerformed\":\"true\""),original.replace("\"guideRound\":1","\"guideRound\":1.5"),
                original.replace("\"guideRound\":1","\"guideRound\":1,\"guideRound\":1"),
                original.replace("\"matchingPrice\":100.00","\"matchingPrice\":100.001"),original.replace("\"cover\":\"\"","\"cover\":\"https://synthetic.invalid/?credential=hidden\"")))unavailable(raw,"1");
    }
    @Test void nestedUnknownFieldsAndArbitraryQuestionTextAreUnavailable(){
        unavailable(encode(candidates()).replace("\"defaultSkuId\":\"9341012\"","\"defaultSkuId\":\"9341012\",\"prompt\":\"synthetic-hidden\""),"1");
        var q=clarify();q.put("questions",List.of(Map.of("topic","CATEGORY","text","Unapproved synthetic text")));unavailable(encode(q),"2");
        q=clarify();q.put("questions",List.of(Map.of("topic","SPECS","text",GuideQuestionTopic.SPECS.question())));unavailable(encode(q),"2");
    }
    @Test void inconsistentCountsDuplicatesAndRoundMismatchFailClosed(){
        var m=candidates();m.put("candidateCount",0);unavailable(encode(m),"1");m=candidates();m.put("candidateCount",2);unavailable(encode(m),"1");
        m=candidates();m.put("products",Collections.nCopies(4,((List<?>)m.get("products")).getFirst()));unavailable(encode(m),"1");
        m=candidates();m.put("queryPerformed",false);unavailable(encode(m),"1");unavailable(encode(candidates()),"2");
        m=clarify();m.put("guideRound",5);unavailable(encode(m),"5");
    }
    @Test void parserBoundsDepthNumbersAndTextBeforeReturningSafeUnavailable(){
        unavailable("{\"extra\":"+"[".repeat(20)+"0"+"]".repeat(20)+"}","1");
        unavailable(encode(candidates()).replace("100.00","9".repeat(65)),"1");
        unavailable(encode(candidates()).replace("Synthetic historical headphones","x".repeat(201)),"1");
    }
    Map<String,Object> ordinary(){
        return new LinkedHashMap<>(Map.of("state","EXECUTED","reason","RESULTS","candidateCount",1,"countScope","REVALIDATED_BM25_TOP_100_WINDOW",
                "filtered",false,"windowFull",false,"products",candidates().get("products"),"durationMs",3));
    }
    @Test void newOrdinarySearchHistoryKeepsSeparateCountScopeAndSupportsLegacyActionOnly(){
        var plan=fallback();plan.put("ordinarySearch",ordinary());var snapshot=reader.read(encode(plan),"3").snapshot();
        assertThat(snapshot.candidateCount()).isZero();assertThat(snapshot.ordinarySearch().candidateCount()).isEqualTo(1);
        assertThat(snapshot.ordinarySearch().products().getFirst().matchingPrice()).isEqualTo(new BigDecimal("100.00"));
        assertThat(reader.read(encode(fallback()),"3").snapshot().ordinarySearch()).isNull();
    }
    @Test void ordinarySearchRejectsUnknownMissingInconsistentAndOutOfScopePayloads(){
        for(String field:ordinary().keySet()){
            var ordinary=ordinary();ordinary.remove(field);var plan=fallback();plan.put("ordinarySearch",ordinary);unavailable(encode(plan),"3");
        }
        for(var edit:List.of(Map.of("state","UNAVAILABLE"),Map.of("candidateCount",0),Map.of("countScope","WHOLE_CATALOG"),Map.of("privatePrompt","synthetic"),Map.of("durationMs",-1))){
            var ordinary=ordinary();ordinary.putAll(edit);var plan=fallback();plan.put("ordinarySearch",ordinary);unavailable(encode(plan),"3");
        }
        var plan=candidates();plan.put("ordinarySearch",ordinary());unavailable(encode(plan),"1");
        plan=fallback();plan.put("reason","UNSUPPORTED_QUERY_LENGTH");plan.put("ordinarySearch",ordinary());unavailable(encode(plan),"3");
    }
    @Test void evidenceProjectionRequiresMatchingPersistedProductQuoteAndOrdinal(){
        var raw=encode(candidates()).replace("\"matchingPrice\":100.00","\"matchingPrice\":100.00,\"recommendation\":{\"state\":\"AVAILABLE\",\"reason\":\"EXACT_PRODUCT_QUOTE\",\"quote\":\"Synthetic excerpt\",\"citationOrdinal\":1}");
        var projection=reader.read(raw,"1");assertThat(projection.state()).isEqualTo("AVAILABLE");
        var correct=new RagMessageCitation(1,1,"Source",1,1,"Synthetic excerpt",934101L);
        for(var citations:List.of(List.<RagMessageCitation>of(),List.of(new RagMessageCitation(1,1,"Source",1,1,"Different",934101L)),List.of(new RagMessageCitation(1,1,"Source",1,1,"Synthetic excerpt",9L)))){
            assertThat(new RagMessageView("synthetic",1,ChatSenderType.ASSISTANT,"Synthetic",ChatMessageStatus.COMPLETED,null,citations,projection).guidePlan().state()).isEqualTo("UNAVAILABLE");
        }
        assertThat(new RagMessageView("synthetic",1,ChatSenderType.ASSISTANT,"Synthetic",ChatMessageStatus.COMPLETED,null,List.of(correct),projection).guidePlan().state()).isEqualTo("AVAILABLE");
        unavailable(raw.replace("\"citationOrdinal\":1","\"citationOrdinal\":2"),"1");
        unavailable(raw.replace("EXACT_PRODUCT_QUOTE","INVENTED"),"1");
    }
    @Test void responseMarksHistoryAndRetainsOrdinaryCitationProjection(){
        var citation=new RagMessageCitation(8,1,"Synthetic source",1,1,"Synthetic quote",9L);
        var projection=reader.read(encode(candidates()),"1");
        var view=new RagMessageView("01M5N000000000000000000000",1,ChatSenderType.ASSISTANT,"Synthetic",ChatMessageStatus.COMPLETED,LocalDateTime.of(2026,10,25,0,0),List.of(citation),projection);
        var response=RagMessageResponse.from(view);assertThat(response.guidePlanHistorical()).isTrue();assertThat(response.citations()).hasSize(1);
        assertThat(response.guidePlanState()).isEqualTo("AVAILABLE");
        var ordinary=new RagMessageView(view.messageNo(),0,ChatSenderType.USER,"Synthetic",ChatMessageStatus.COMPLETED,view.createdAt(),List.of(),null);
        assertThat(RagMessageResponse.from(ordinary).guidePlanState()).isEqualTo("NONE");assertThat(RagMessageResponse.from(ordinary).guidePlan()).isNull();
    }
    Map<String,Object> assessment(){
        return new LinkedHashMap<>(Map.of("basis","CURRENT_CATALOG_SAME_SKU","comparisonScope","DISPLAYED_MATCHING_SKUS",
                "constraints",Map.of("categoryId","934001","budgetMin",80,"budgetMax",120,"specificationCount",1,"excludedBrandCount",1,"onlyInStock",true),
                "scenario","commute","scenarioMatches",List.of(Map.of("productId","934101","state","UNAVAILABLE","reason","NO_PRODUCT_EVIDENCE")),"priceComparisons",List.of()));
    }
    @Test void assessmentHistoryIsOptionalForLegacyAndRequiresConsistentProductFacts(){
        var m=candidates();m.put("assessment",assessment());var p=reader.read(encode(m),"1");assertThat(p.state()).isEqualTo("AVAILABLE");
        assertThat(p.snapshot().assessment().constraints().budgetMin()).isEqualTo(new BigDecimal("80.00"));
        assertThat(reader.read(encode(candidates()),"1").snapshot().assessment()).isNull();
        var a=assessment();a.put("scenarioMatches",List.of(Map.of("productId","934101","state","AVAILABLE","reason","EXPLICIT_POSITIVE_SOURCE_STATEMENT","citationOrdinal",1)));m.put("assessment",a);unavailable(encode(m),"1");
        m=clarify();m.put("assessment",assessment());unavailable(encode(m),"2");
    }
    @Test void assessmentMissingPrimitiveFieldsUnknownClaimsAndInventedComparisonAreUnavailable(){
        for(String field:List.of("categoryId","specificationCount","excludedBrandCount","onlyInStock")){
            var c=new LinkedHashMap<>((Map<?,?>)assessment().get("constraints"));c.remove(field);var a=assessment();a.put("constraints",c);var m=candidates();m.put("assessment",a);unavailable(encode(m),"1");
        }
        for(var edit:List.of(Map.of("modelClaim","Synthetic hidden text"),Map.of("comparisonScope","WHOLE_CATALOG"),Map.of("scenarioMatches",List.of()),Map.of("priceComparisons",List.of(Map.of("leftProductId","934101","rightProductId","99","relation","LESS","difference",1))))){
            var a=assessment();a.putAll(edit);var m=candidates();m.put("assessment",a);unavailable(encode(m),"1");
        }
    }
    Map<String,Object> assessedCandidate(String quote,String version,boolean positive){
        var m=candidates();var p=new LinkedHashMap<String,Object>((Map<String,Object>)((List<?>)m.get("products")).getFirst());
        p.put("recommendation",Map.of("state","AVAILABLE","reason","EXACT_PRODUCT_QUOTE","quote",quote,"citationOrdinal",1));m.put("products",List.of(p));
        var a=assessment();if(version!=null)a.put("scenarioPolicy",version);
        a.put("scenarioMatches",List.of(positive?Map.of("productId","934101","state","AVAILABLE","reason","EXPLICIT_POSITIVE_SOURCE_STATEMENT","citationOrdinal",1)
                :Map.of("productId","934101","state","UNAVAILABLE","reason","AMBIGUOUS_SOURCE_STATEMENT")));
        m.put("assessment",a);return m;
    }
    @Test void scenarioPolicyProvenanceKeepsSafeLegacyHistoryAndRejectsUnknownVersions(){
        String quote="本商品适合commute。";
        for(String version:List.of(GuideScenarioEvidencePolicy.LEGACY_VERSION,GuideScenarioEvidencePolicy.VERSION)){
            var p=reader.read(encode(assessedCandidate(quote,version,true)),"1");assertThat(p.state()).isEqualTo("AVAILABLE");assertThat(p.snapshot().assessment().scenarioPolicy()).isEqualTo(version);
        }
        var legacy=reader.read(encode(assessedCandidate(quote,null,true)),"1");assertThat(legacy.state()).isEqualTo("AVAILABLE");assertThat(legacy.snapshot().assessment().scenarioPolicy()).isEqualTo(GuideScenarioEvidencePolicy.LEGACY_VERSION);
        unavailable(encode(assessedCandidate(quote,"UNKNOWN_VERSION",true)),"1");
    }
    @Test void legacyLabelCannotBypassCurrentQualityRevalidationOfUncertainClaims(){
        String quote="本商品可能适合commute。";
        unavailable(encode(assessedCandidate(quote,null,true)),"1");
        for(String version:List.of(GuideScenarioEvidencePolicy.LEGACY_VERSION,GuideScenarioEvidencePolicy.VERSION))unavailable(encode(assessedCandidate(quote,version,true)),"1");
        var p=reader.read(encode(assessedCandidate(quote,GuideScenarioEvidencePolicy.VERSION,false)),"1");assertThat(p.state()).isEqualTo("AVAILABLE");
        var citation=new RagMessageCitation(1,1,"Source",1,1,quote,934101L);
        var message=new RagMessageView("synthetic",1,ChatSenderType.ASSISTANT,"Historical text",ChatMessageStatus.COMPLETED,null,List.of(citation),p);
        assertThat(message.guidePlan().state()).isEqualTo("AVAILABLE");
    }
    @Test void canonicalPublicMediaPathsSurviveHistoryButExternalSignedOrMalformedLinksDoNot(){
        String raw=encode(candidates());
        for(String id:List.of("1","9223372036854775807")){
            String cover="/api/v1/files/"+id+"/content";var projection=reader.read(raw.replace("\"cover\":\"\"","\"cover\":\""+cover+"\""),"1");
            assertThat(projection.state()).isEqualTo("AVAILABLE");assertThat(projection.snapshot().products().getFirst().product().cover()).isEqualTo(cover);
        }
        for(String cover:List.of("https://synthetic.invalid/a","//synthetic.invalid/a","/api/v1/files/1/content?signature=synthetic","/api/v1/files/0/content","/api/v1/files/-1/content","/api/v1/files/9223372036854775808/content","/api/v1/files/../content","/api/v1/files/1%2F2/content","/api/v1/files/1/content#fragment"))unavailable(raw.replace("\"cover\":\"\"","\"cover\":\""+cover+"\""),"1");
    }
}
