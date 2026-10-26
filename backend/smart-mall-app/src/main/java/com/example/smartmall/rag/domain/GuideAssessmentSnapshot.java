package com.example.smartmall.rag.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/** Bounded, reproducible reasons: current same-SKU constraints, attributed scenario statements and displayed prices. */
public record GuideAssessmentSnapshot(String basis,String comparisonScope,Constraints constraints,String scenario,
        List<ScenarioMatch> scenarioMatches,List<PriceComparison> priceComparisons,String scenarioPolicy) {
    public GuideAssessmentSnapshot(String basis,String comparisonScope,Constraints constraints,String scenario,List<ScenarioMatch> scenarioMatches,List<PriceComparison> priceComparisons){
        this(basis,comparisonScope,constraints,scenario,scenarioMatches,priceComparisons,GuideScenarioEvidencePolicy.VERSION);
    }
    public GuideAssessmentSnapshot {
        if(scenarioPolicy==null)scenarioPolicy=GuideScenarioEvidencePolicy.LEGACY_VERSION;
        scenarioMatches=List.copyOf(scenarioMatches);priceComparisons=List.copyOf(priceComparisons);
        if(!"CURRENT_CATALOG_SAME_SKU".equals(basis) || !"DISPLAYED_MATCHING_SKUS".equals(comparisonScope) || constraints==null
                || !Set.of(GuideScenarioEvidencePolicy.LEGACY_VERSION,GuideScenarioEvidencePolicy.VERSION).contains(scenarioPolicy)
                || scenario==null || scenario.isBlank() || scenario.length()>200 || scenario.chars().anyMatch(Character::isISOControl)
                || scenarioMatches.isEmpty() || scenarioMatches.size()>3 || priceComparisons.size()>3)throw invalid();
    }
    public record Constraints(String categoryId,BigDecimal budgetMin,BigDecimal budgetMax,int specificationCount,int excludedBrandCount,boolean onlyInStock){
        public Constraints{
            if(!id(categoryId) || budgetMin==null && budgetMax==null || specificationCount<0 || specificationCount>10 || excludedBrandCount<0 || excludedBrandCount>10)throw invalid();
            budgetMin=money(budgetMin);budgetMax=money(budgetMax);
            if(budgetMin!=null && budgetMax!=null && budgetMin.compareTo(budgetMax)>0)throw invalid();
        }
    }
    public record ScenarioMatch(String productId,String state,String reason,Integer citationOrdinal){
        public ScenarioMatch{
            if(!id(productId))throw invalid();
            if("AVAILABLE".equals(state)){
                if(!"EXPLICIT_POSITIVE_SOURCE_STATEMENT".equals(reason) || citationOrdinal==null || citationOrdinal<1 || citationOrdinal>3)throw invalid();
            }else if(!"UNAVAILABLE".equals(state) || !Set.of("NO_PRODUCT_EVIDENCE","NO_EXPLICIT_SCENARIO_STATEMENT","AMBIGUOUS_SOURCE_STATEMENT").contains(reason) || citationOrdinal!=null)throw invalid();
        }
        public static ScenarioMatch evaluate(GuidePlanSnapshot.Product product,String scenario){
            var evidence=product.recommendation();String id=product.product().id();
            if(evidence==null || !"AVAILABLE".equals(evidence.state()))return new ScenarioMatch(id,"UNAVAILABLE","NO_PRODUCT_EVIDENCE",null);
            String rejection=GuideScenarioEvidencePolicy.rejectionReason(product.product().title(),scenario,evidence.quote());
            if(rejection!=null)return new ScenarioMatch(id,"UNAVAILABLE",rejection,null);
            return new ScenarioMatch(id,"AVAILABLE","EXPLICIT_POSITIVE_SOURCE_STATEMENT",evidence.citationOrdinal());
        }
    }
    public record PriceComparison(String leftProductId,String rightProductId,String relation,BigDecimal difference){
        public PriceComparison{
            difference=money(difference);
            if(!id(leftProductId) || !id(rightProductId) || leftProductId.equals(rightProductId) || difference==null
                    || !Set.of("LESS","EQUAL","GREATER").contains(relation) || (difference.signum()==0)!=relation.equals("EQUAL"))throw invalid();
        }
        public static PriceComparison between(GuidePlanSnapshot.Product a,GuidePlanSnapshot.Product b){
            int compare=a.matchingPrice().compareTo(b.matchingPrice());
            return new PriceComparison(a.product().id(),b.product().id(),compare<0?"LESS":compare>0?"GREATER":"EQUAL",a.matchingPrice().subtract(b.matchingPrice()).abs());
        }
    }
    public void validateAgainst(List<GuidePlanSnapshot.Product> products){
        if(products==null || products.isEmpty() || products.size()>3 || scenarioMatches.size()!=products.size())throw invalid();
        for(int n=0;n<products.size();n++){
            var p=products.get(n);
            if(!constraints.categoryId().equals(p.product().categoryId())
                    || constraints.budgetMin()!=null && p.matchingPrice().compareTo(constraints.budgetMin())<0
                    || constraints.budgetMax()!=null && p.matchingPrice().compareTo(constraints.budgetMax())>0
                    || !scenarioMatches.get(n).equals(ScenarioMatch.evaluate(p,scenario)))throw invalid();
        }
        var expected=new ArrayList<PriceComparison>();
        for(int left=0;left<products.size();left++)for(int right=left+1;right<products.size();right++)expected.add(PriceComparison.between(products.get(left),products.get(right)));
        if(!expected.equals(priceComparisons))throw invalid();
    }
    private static BigDecimal money(BigDecimal value){
        if(value==null)return null;
        if(value.signum()<0 || value.stripTrailingZeros().scale()>2 || value.compareTo(new BigDecimal("9999999999.99"))>0)throw invalid();
        return value.setScale(2,RoundingMode.UNNECESSARY);
    }
    private static boolean id(String value){try{return value!=null && value.matches("[1-9][0-9]{0,18}") && Long.parseLong(value)>0;}catch(NumberFormatException ex){return false;}}
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("Invalid guide assessment.");}
}
