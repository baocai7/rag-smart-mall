// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入非空检查和可空值一致性比较工具。
import java.util.Objects;
// 代际发布凭据，绑定重建任务、发布授权者、worker和租约令牌。
public record ProductPublicationClaim(ProductRebuildJob job,long publishedBy,String owner,String token) {
    // 发布领取凭据必须包含任务、正发布授权用户ID、非空worker和本次随机租约令牌。
    public ProductPublicationClaim {Objects.requireNonNull(job);
        // 先区分缺失值与已提供值，仅对已提供的可选条件执行后续处理。
        if(publishedBy<=0||owner==null||owner.isBlank()||token==null||token.isBlank())throw new IllegalArgumentException("Invalid publication claim.");}
}
