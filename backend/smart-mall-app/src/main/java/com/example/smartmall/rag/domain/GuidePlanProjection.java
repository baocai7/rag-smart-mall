package com.example.smartmall.rag.domain;

public record GuidePlanProjection(String state,GuidePlanSnapshot snapshot) {
    public GuidePlanProjection {
        if(state==null || !java.util.Set.of("NONE","AVAILABLE","UNAVAILABLE").contains(state)
                || "AVAILABLE".equals(state)!=(snapshot!=null)) throw new IllegalArgumentException("Invalid guide plan projection.");
    }
    public static GuidePlanProjection none(){return new GuidePlanProjection("NONE",null);}
    public static GuidePlanProjection unavailable(){return new GuidePlanProjection("UNAVAILABLE",null);}
}
