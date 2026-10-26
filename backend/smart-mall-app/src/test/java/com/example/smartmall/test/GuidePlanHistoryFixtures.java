package com.example.smartmall.test;

import com.example.smartmall.rag.domain.GuideQuestionTopic;
import java.math.BigDecimal;
import java.util.*;

/** Pure synthetic JSON-shaped plans for bounded history projection tests. */
public final class GuidePlanHistoryFixtures {
    private GuidePlanHistoryFixtures(){}
    private static LinkedHashMap<String,Object> base(String outcome,String reason,int round,int count,boolean queried){
        var m=new LinkedHashMap<String,Object>();m.put("outcome",outcome);m.put("reason",reason);m.put("guideRound",round);
        m.put("candidateCount",count);m.put("queryPerformed",queried);m.put("countScope","REVALIDATED_TOP_100_WINDOW");
        m.put("windowFull",false);m.put("indexStale",false);m.put("questions",List.of());m.put("products",List.of());return m;
    }
    public static LinkedHashMap<String,Object> candidates(){
        var m=base("CANDIDATES","SUFFICIENT_WINDOW",1,1,true);
        m.put("products",List.of(Map.of("product",Map.of("id","934101","title","Synthetic historical headphones","brand","Allowed","cover","",
                "categoryId","934001","categoryName","History headphones","subtitle","","defaultSkuId","9341012"),"matchingPrice",new BigDecimal("100.00"))));return m;
    }
    public static LinkedHashMap<String,Object> clarify(){
        var m=base("CLARIFY","MISSING_CATEGORY",2,0,false);m.put("questions",List.of(Map.of("topic","CATEGORY","text",GuideQuestionTopic.CATEGORY.question())));return m;
    }
    public static LinkedHashMap<String,Object> fallback(){
        var m=base("SEARCH_FALLBACK","ROUND_LIMIT",3,0,false);m.put("fallbackAction","ORDINARY_SEARCH");return m;
    }
}
