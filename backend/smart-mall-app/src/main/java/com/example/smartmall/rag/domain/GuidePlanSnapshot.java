package com.example.smartmall.rag.domain;

import java.math.BigDecimal;
import java.util.*;

/** Historical public plan values, bounded source evidence and declared assessment facts; no raw metadata or model prose. */
public record GuidePlanSnapshot(String outcome,String reason,int guideRound,int candidateCount,boolean queryPerformed,
        String countScope,boolean windowFull,boolean indexStale,List<Question> questions,List<Product> products,String fallbackAction,OrdinarySearch ordinarySearch,GuideAssessmentSnapshot assessment) {
    private static final Set<String> REASONS=Set.of("MISSING_CATEGORY","MISSING_PREFERENCES","NEEDS_NARROWING",
            "NO_CANDIDATES_IN_WINDOW","SUFFICIENT_WINDOW","ROUND_LIMIT","UNSUPPORTED_QUERY_LENGTH","UNSUPPORTED_REQUEST_SCOPE",
            "PROMPT_UNAVAILABLE","MODEL_QUOTA_EXHAUSTED","MODEL_UNAVAILABLE","INCOMPLETE_OUTPUT","INVALID_OUTPUT");
    public GuidePlanSnapshot {
        questions=questions==null?List.of():List.copyOf(questions);products=products==null?List.of():List.copyOf(products);
        if(assessment!=null){if(!"CANDIDATES".equals(outcome))throw invalid();assessment.validateAgainst(products);}
        if(ordinarySearch!=null && !"SEARCH_FALLBACK".equals(outcome))throw invalid();
        if(ordinarySearch!=null){
            if(Set.of("UNSUPPORTED_QUERY_LENGTH","UNSUPPORTED_REQUEST_SCOPE").contains(reason)){
                if(!"NOT_EXECUTED".equals(ordinarySearch.state()) || !reason.equals(ordinarySearch.reason()))throw invalid();
            }else if("NOT_EXECUTED".equals(ordinarySearch.state()))throw invalid();
        }
        if(outcome==null || reason==null || !Set.of("CLARIFY","CANDIDATES","SEARCH_FALLBACK").contains(outcome) || !REASONS.contains(reason)
                || guideRound<1 || guideRound>5 || candidateCount<0 || candidateCount>100
                || !"REVALIDATED_TOP_100_WINDOW".equals(countScope) || !queryPerformed && (candidateCount!=0 || windowFull || indexStale)
                || questions.size()>2 || products.size()>3) throw invalid();
        if("CLARIFY".equals(outcome)) {
            if(questions.isEmpty() || !products.isEmpty() || fallbackAction!=null || guideRound==5
                    || !Set.of("MISSING_CATEGORY","MISSING_PREFERENCES","NEEDS_NARROWING","NO_CANDIDATES_IN_WINDOW").contains(reason)) throw invalid();
            Set<String> allowed=switch(reason){
                case "MISSING_CATEGORY" -> Set.of("CATEGORY","BUDGET","SCENARIO");
                case "MISSING_PREFERENCES" -> Set.of("BUDGET","SCENARIO");
                case "NEEDS_NARROWING" -> Set.of("BUDGET","SPECS");
                default -> Set.of("CONSTRAINTS");
            };
            if(questions.stream().anyMatch(q->!allowed.contains(q.topic())) || "MISSING_CATEGORY".equals(reason) && queryPerformed
                    || "MISSING_PREFERENCES".equals(reason) && (!queryPerformed || candidateCount==0)
                    || "NEEDS_NARROWING".equals(reason) && (!queryPerformed || candidateCount<=20 && !windowFull)
                    || "NO_CANDIDATES_IN_WINDOW".equals(reason) && (!queryPerformed || candidateCount!=0)) throw invalid();
        } else if("CANDIDATES".equals(outcome)) {
            if(!"SUFFICIENT_WINDOW".equals(reason) || !queryPerformed || windowFull || !questions.isEmpty() || products.isEmpty()
                    || products.size()!=Math.min(3,candidateCount) || candidateCount>20 || fallbackAction!=null) throw invalid();
        } else if(!questions.isEmpty() || !products.isEmpty() || !"ORDINARY_SEARCH".equals(fallbackAction)
                || Set.of("MISSING_CATEGORY","MISSING_PREFERENCES","NEEDS_NARROWING","NO_CANDIDATES_IN_WINDOW","SUFFICIENT_WINDOW").contains(reason)) throw invalid();
        if(questions.stream().map(Question::topic).distinct().count()!=questions.size()
                || products.stream().map(p->p.product().id()).distinct().count()!=products.size()
                || products.stream().map(p->p.product().defaultSkuId()).distinct().count()!=products.size()) throw invalid();
        int ordinal=1;
        for(var product:products)if(product.recommendation()!=null && "AVAILABLE".equals(product.recommendation().state())) {
            if(product.recommendation().citationOrdinal()!=ordinal++)throw invalid();
        }
    }
    public record OrdinarySearch(String state,String reason,int candidateCount,String countScope,boolean filtered,boolean windowFull,List<Product> products,int durationMs){
        public OrdinarySearch{
            products=products==null?List.of():List.copyOf(products);
            if(!"REVALIDATED_BM25_TOP_100_WINDOW".equals(countScope) || candidateCount<0 || candidateCount>100 || durationMs<0 || products.size()>10
                    || products.stream().anyMatch(p->p.recommendation()!=null)
                    || products.stream().map(p->p.product().id()).distinct().count()!=products.size()
                    || products.stream().map(p->p.product().defaultSkuId()).distinct().count()!=products.size())throw invalid();
            if("EXECUTED".equals(state)){
                if(!(candidateCount==0?"NO_CANDIDATES_IN_WINDOW":"RESULTS").equals(reason) || products.size()!=Math.min(10,candidateCount))throw invalid();
            }else if(!Set.of("NOT_EXECUTED","UNAVAILABLE").contains(state) || candidateCount!=0 || !products.isEmpty() || filtered || windowFull || durationMs!=0
                    || !("UNAVAILABLE".equals(state)?"DEPENDENCY_UNAVAILABLE".equals(reason):Set.of("UNSUPPORTED_QUERY_LENGTH","UNSUPPORTED_REQUEST_SCOPE").contains(reason)))throw invalid();
        }
    }
    public record Question(String topic,String text) {
        public Question {
            GuideQuestionTopic known;
            try{known=GuideQuestionTopic.valueOf(topic);}catch(RuntimeException ex){throw invalid();}
            if(!known.question().equals(text))throw invalid();
        }
    }
    public record Product(Card product,BigDecimal matchingPrice,Recommendation recommendation) {
        public Product(Card product,BigDecimal matchingPrice){this(product,matchingPrice,null);}
        public Product {
            if(product==null || matchingPrice==null || matchingPrice.signum()<0 || matchingPrice.stripTrailingZeros().scale()>2
                    || matchingPrice.compareTo(new BigDecimal("9999999999.99"))>0) throw invalid();
            matchingPrice=matchingPrice.setScale(2,java.math.RoundingMode.UNNECESSARY);
        }
    }
    /** This is a source excerpt, not a model claim about suitability or relative quality. */
    public record Recommendation(String state,String reason,String quote,Integer citationOrdinal) {
        public Recommendation {
            if("AVAILABLE".equals(state)) {
                if(!"EXACT_PRODUCT_QUOTE".equals(reason) || quote==null || quote.isBlank() || quote.length()>500
                        || quote.chars().anyMatch(Character::isISOControl) || citationOrdinal==null || citationOrdinal<1 || citationOrdinal>3)throw invalid();
            } else if(!"UNAVAILABLE".equals(state) || !Set.of("NO_PRODUCT_EVIDENCE","RETRIEVAL_UNAVAILABLE","INVALID_EVIDENCE","CITATION_LIMIT_REACHED").contains(reason)
                    || quote!=null || citationOrdinal!=null)throw invalid();
        }
    }
    public record Card(String id,String title,String brand,String cover,String categoryId,String categoryName,String subtitle,String defaultSkuId) {
        public Card {
            if(!GuidePlanSnapshot.id(id) || !GuidePlanSnapshot.id(categoryId) || !GuidePlanSnapshot.id(defaultSkuId) || !text(title,200,true) || !text(brand,128,false)
                    || !text(categoryName,128,true) || !text(subtitle,255,false) || !GuidePlanSnapshot.cover(cover)) throw invalid();
        }
    }
    private static boolean cover(String value){
        if(value==null || value.isEmpty())return true;
        String prefix="/api/v1/files/",suffix="/content";
        return value.startsWith(prefix) && value.endsWith(suffix) && value.length()>prefix.length()+suffix.length()
                && id(value.substring(prefix.length(),value.length()-suffix.length()));
    }
    private static boolean id(String value) {
        try{return value!=null && value.matches("[1-9][0-9]{0,18}") && Long.parseLong(value)>0;}catch(NumberFormatException ex){return false;}
    }
    private static boolean text(String value,int limit,boolean required){return value==null?!required:value.length()<=limit && (!required || !value.isBlank());}
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("Invalid historical guide plan.");}
}
