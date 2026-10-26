package com.example.smartmall.rag.domain;

import java.math.BigDecimal;
import java.util.List;

/** Source-quoted labels only. IDs, SKU codes and state mutations require a later mapping boundary. */
public record GuideSlotProposal(Term category, Budget budget, Term scenario, List<Spec> specs,
        List<Term> excludeBrands) {
    public GuideSlotProposal {
        specs=List.copyOf(specs);excludeBrands=List.copyOf(excludeBrands);
        if (specs.size()>10 || excludeBrands.size()>10) throw new IllegalArgumentException("Proposal exceeds its schema.");
    }
    public boolean empty() { return category==null && budget==null && scenario==null && specs.isEmpty() && excludeBrands.isEmpty(); }
    public record Term(String value,String quote) { }
    public record Spec(String name,String value,String quote) { }
    public record Budget(BigDecimal min,BigDecimal max,String quote) { }
}
