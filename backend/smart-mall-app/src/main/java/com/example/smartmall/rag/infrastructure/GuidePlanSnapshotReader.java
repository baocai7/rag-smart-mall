package com.example.smartmall.rag.infrastructure;

import com.example.smartmall.rag.domain.*;
import com.fasterxml.jackson.core.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.cfg.JsonNodeFeature;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Reads only SQL-selected guidePlan and round, never the metadata envelope or arbitrary future fields. */
@Component
public class GuidePlanSnapshotReader {
    private static final Set<String> REQUIRED=Set.of("outcome","reason","guideRound","candidateCount","queryPerformed","countScope",
            "windowFull","indexStale","questions","products");
    private final ObjectMapper json;
    public GuidePlanSnapshotReader(){
        var factory=JsonFactory.builder().streamReadConstraints(StreamReadConstraints.builder().maxNestingDepth(16).maxStringLength(16000).maxNumberLength(64).build())
                .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();
        json=JsonMapper.builder(factory).disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).disable(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES)
                .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT).enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    }
    public GuidePlanProjection read(String plan,String round){
        if(plan==null)return GuidePlanProjection.none();
        if(plan.length()>16000 || "!".equals(plan) || round==null || !round.matches("[1-5]"))return GuidePlanProjection.unavailable();
        try {
            var tree=json.readTree(plan);
            if(tree==null || !tree.isObject() || !REQUIRED.stream().allMatch(tree::hasNonNull)
                    || !tree.path("questions").isArray() || !tree.path("products").isArray())return GuidePlanProjection.unavailable();
            if(tree.hasNonNull("ordinarySearch")){
                var ordinary=tree.path("ordinarySearch");
                if(!ordinary.isObject() || !Set.of("state","reason","candidateCount","countScope","filtered","windowFull","products","durationMs").stream().allMatch(ordinary::hasNonNull)
                        || !ordinary.path("products").isArray())return GuidePlanProjection.unavailable();
            }
            if(tree.hasNonNull("assessment")){
                var assessment=tree.path("assessment");var constraints=assessment.path("constraints");
                if(!assessment.isObject() || !Set.of("basis","comparisonScope","constraints","scenario","scenarioMatches","priceComparisons").stream().allMatch(assessment::hasNonNull)
                        || !constraints.isObject() || !Set.of("categoryId","specificationCount","excludedBrandCount","onlyInStock").stream().allMatch(constraints::hasNonNull)
                        || !assessment.path("scenarioMatches").isArray() || !assessment.path("priceComparisons").isArray())return GuidePlanProjection.unavailable();
                for(var match:assessment.path("scenarioMatches"))if(!Set.of("productId","state","reason").stream().allMatch(match::hasNonNull))return GuidePlanProjection.unavailable();
                for(var pair:assessment.path("priceComparisons"))if(!Set.of("leftProductId","rightProductId","relation","difference").stream().allMatch(pair::hasNonNull))return GuidePlanProjection.unavailable();
            }
            var snapshot=json.treeToValue(tree,GuidePlanSnapshot.class);
            if(snapshot.guideRound()!=Integer.parseInt(round))return GuidePlanProjection.unavailable();
            return new GuidePlanProjection("AVAILABLE",snapshot);
        }catch(Exception ex){return GuidePlanProjection.unavailable();}
    }
}
