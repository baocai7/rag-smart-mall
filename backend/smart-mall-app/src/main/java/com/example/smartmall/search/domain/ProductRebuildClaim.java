// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 已领取的重建任务及worker、租约令牌，后续预算和检查点更新据此检查所有权。
public record ProductRebuildClaim(ProductRebuildJob job,String owner,String token) {
    // 重建领取凭据必须带任务、非空worker和非空随机令牌，否则不能用于后续受保护更新。
    public ProductRebuildClaim {if(job==null || owner==null || owner.isBlank() || token==null || token.isBlank())throw new IllegalArgumentException("Invalid rebuild claim.");}
}
