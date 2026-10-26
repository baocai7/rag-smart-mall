package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.rag.domain.*;
import com.fasterxml.jackson.databind.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Synthetic policy reference corpus, never an independent natural-language quality benchmark. */
class GuideScenarioQualityTests {
    @Test void referenceCorpusMustNotPromoteUncertainOrForeignStatementsToScenarioEvidence()throws Exception{
        var json=new ObjectMapper();byte[] raw;
        try(var input=getClass().getResourceAsStream("/rag/guide-scenario-quality-v1.json")){assertThat(input).isNotNull();raw=input.readAllBytes();}
        var dataset=json.readTree(raw);var results=new ArrayList<Map<String,Object>>();var families=new TreeMap<String,Integer>();var ids=new HashSet<String>();
        int tp=0,tn=0,fp=0,fn=0;
        for(var c:dataset.path("cases")){
            String id=c.path("id").asText();assertThat(ids.add(id)).as(id).isTrue();
            String family=c.path("family").asText(),scenario=c.path("scenario").asText(),expected=c.path("expectedState").asText();families.merge(family,1,Integer::sum);
            assertThat(expected).isIn("AVAILABLE","UNAVAILABLE");assertThat(c.path("rationale").asText()).isNotBlank();
            var evidence=c.path("quote").isNull()?new GuidePlanSnapshot.Recommendation("UNAVAILABLE","NO_PRODUCT_EVIDENCE",null,null)
                    :new GuidePlanSnapshot.Recommendation("AVAILABLE","EXACT_PRODUCT_QUOTE",c.path("quote").asText(),1);
            var product=new GuidePlanSnapshot.Product(new GuidePlanSnapshot.Card("9","Synthetic headphones","Allowed","","7","Synthetic","","91"),new BigDecimal("100"),evidence);
            var actual=GuideAssessmentSnapshot.ScenarioMatch.evaluate(product,scenario);
            boolean positive="AVAILABLE".equals(expected),accepted="AVAILABLE".equals(actual.state());
            if(positive){if(accepted)tp++;else fn++;}else{if(accepted)fp++;else tn++;}
            results.add(Map.of("id",id,"family",family,"expectedState",expected,"actualState",actual.state(),"actualReason",actual.reason(),"matches",expected.equals(actual.state())));
        }
        Path output=Path.of(System.getProperty("smartmall.gate.guide-scenario-quality-output","target/gates/guide-scenario-quality.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        json.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("policyVersion",GuideScenarioEvidencePolicy.VERSION,"datasetVersion",dataset.path("datasetVersion").asText(),"datasetSha256",HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw)),
                "scope",dataset.path("annotationScope").asText(),"cases",results,"families",families,"metrics",Map.of("total",results.size(),"truePositive",tp,"trueNegative",tn,"falsePositive",fp,"falseNegative",fn)));
        assertThat(fp).as("Unsupported positive claims: %s",results.stream().filter(c->!Boolean.TRUE.equals(c.get("matches"))).map(c->c.get("id")).toList()).isZero();
        assertThat(fn).as("Explicit positive reference statements must remain available").isZero();
    }
}
