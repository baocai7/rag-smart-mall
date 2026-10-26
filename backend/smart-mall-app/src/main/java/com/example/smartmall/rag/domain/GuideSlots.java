package com.example.smartmall.rag.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Explicit, replaceable short-term preferences. No inferred history or raw conversation text. */
public record GuideSlots(String categoryId, BigDecimal budgetMin, BigDecimal budgetMax, String scenario,
        Map<String,String> specs, List<String> excludeBrands, boolean onlyInStock) {
    public GuideSlots {
        if (categoryId != null) {
            if (!categoryId.matches("[1-9][0-9]{0,18}")) throw new IllegalArgumentException("Invalid categoryId.");
            try { Long.parseLong(categoryId); } catch (NumberFormatException ex) { throw new IllegalArgumentException("Invalid categoryId."); }
        }
        if (!price(budgetMin) || !price(budgetMax)
                || budgetMin != null && budgetMax != null && budgetMin.compareTo(budgetMax)>0
                || scenario != null && !text(scenario,200)) throw new IllegalArgumentException("Invalid guide slot bounds.");
        specs = specs == null ? Map.of() : specs;
        excludeBrands = excludeBrands == null ? List.of() : excludeBrands;
        if (specs.size()>10 || specs.entrySet().stream().anyMatch(e -> e.getKey()==null
                || !e.getKey().matches("[A-Za-z0-9_-]{1,64}") || !text(e.getValue(),128))
                || excludeBrands.size()>10 || excludeBrands.stream().anyMatch(b -> !text(b,128))) {
            throw new IllegalArgumentException("Invalid guide slot schema.");
        }
        specs=Map.copyOf(specs); excludeBrands=excludeBrands.stream().distinct().toList();
    }
    public static GuideSlots empty() { return new GuideSlots(null,null,null,null,Map.of(),List.of(),false); }
    private static boolean price(BigDecimal v) { return v==null || v.signum()>=0
            && v.stripTrailingZeros().scale()<=2 && v.compareTo(new BigDecimal("9999999999.99"))<=0; }
    private static boolean text(String v,int max) { return v!=null && !v.isBlank() && v.length()<=max
            && v.equals(v.trim()) && v.codePoints().noneMatch(Character::isISOControl); }
}
