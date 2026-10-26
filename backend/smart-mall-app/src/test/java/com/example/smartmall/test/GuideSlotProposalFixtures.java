package com.example.smartmall.test;

public final class GuideSlotProposalFixtures {
    private GuideSlotProposalFixtures() { }
    public static final String MESSAGE="耳机，预算80到120元，通勤，颜色黑色，不要品牌A";
    public static final String EMPTY="{\"category\":null,\"budget\":null,\"scenario\":null,\"specs\":[],\"excludeBrands\":[]}";
    public static final String VALID="""
            {"category":{"value":"耳机","quote":"耳机"},
             "budget":{"min":80,"max":120,"quote":"80到120元"},
             "scenario":{"value":"通勤","quote":"通勤"},
             "specs":[{"name":"颜色","value":"黑色","quote":"颜色黑色"}],
             "excludeBrands":[{"value":"品牌A","quote":"不要品牌A"}]}
            """;
}
