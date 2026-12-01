package com.example.smartmall.rag.domain;

// 描述历史导购方案是否可展示：NONE 无方案，AVAILABLE 有可用快照，UNAVAILABLE 快照不可用。
// 字段 state：可用性或执行状态代码。
// 字段 snapshot：对应的历史方案快照。
public record GuidePlanProjection(String state,GuidePlanSnapshot snapshot) {
    // 校验展示状态必须与快照存在性一致。
    public GuidePlanProjection {
        // 只允许三种展示状态，且仅 AVAILABLE 必须同时拥有快照。
        if(state==null || !java.util.Set.of("NONE","AVAILABLE","UNAVAILABLE").contains(state)
                || "AVAILABLE".equals(state)!=(snapshot!=null)) throw new IllegalArgumentException("Invalid guide plan projection.");
    }
    // 构造消息本来就没有导购方案的投影。
    public static GuidePlanProjection none(){return new GuidePlanProjection("NONE",null);}
    // 构造存在导购痕迹但方案不可安全展示的投影。
    public static GuidePlanProjection unavailable(){return new GuidePlanProjection("UNAVAILABLE",null);}
}
