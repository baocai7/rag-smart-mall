package com.example.smartmall.search.application;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Cross-module application input; callers do not import search domain or storage contracts. */
public record GuideCandidateRequest(String text,String categoryId,BigDecimal budgetMin,BigDecimal budgetMax,
        String scenario,Map<String,String> specs,List<String> excludeBrands,boolean onlyInStock) {
    public GuideCandidateRequest {
        specs=specs==null?Map.of():Map.copyOf(specs);excludeBrands=excludeBrands==null?List.of():List.copyOf(excludeBrands);
    }
}
