// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
/** ES boundary; all calls must run outside the database transaction. */
// 商品代际发布的ES端口，观察别名、核验目标及版本覆盖后原子切换读别名。
public interface ProductIndexPublication {
    // 只读观察索引UUID、别名或发布指向，供后续身份和状态保护使用。
    AliasState inspect(ProductRebuildJob job);
    // 检查已经构建的目标代际确实存在且符合任务固定的索引契约。
    void verifyTarget(ProductRebuildJob job);
    // 逐条检查目标索引包含要求的最低业务版本、外部版本和可搜索状态。
    boolean covers(ProductRebuildJob job,List<Requirement> requirements);
    // 原子移除源代读别名并绑定目标代；源别名必须仍存在，用于拒绝迟到的重复切换。
    void switchAlias(ProductRebuildJob job);
    // 固定枚举含义：SOURCE：别名仍在源代际；TARGET：别名已到目标代际；CONFLICT：别名既不符源代也不符目标代。
    enum AliasState { SOURCE,TARGET,CONFLICT }
    // 发布目标必须覆盖的商品最低版本与可选索引资格要求。
    record Requirement(long productId,long minimumVersion,Boolean indexable) {
        // 创建不可变值对象时规范化输入并校验本模型的不变量，集合使用防御性副本。
        public Requirement {if(productId<=0||minimumVersion<0||minimumVersion==Long.MAX_VALUE)throw new IllegalArgumentException("Invalid publication requirement.");}
    }
}
