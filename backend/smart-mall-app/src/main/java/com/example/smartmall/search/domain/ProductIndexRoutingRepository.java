// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入可选结果，明确区分记录存在和缺失。
import java.util.Optional;

// 商品索引路由读取及放弃尚未发布在建代际的SQL端口。
public interface ProductIndexRoutingRepository {
    // 按当前索引命名空间与业务标识读取持久化记录，避免跨部署查阅任务。
    Optional<ProductIndexRoute> find(String namespace);
    // 仅对尚未发布的在建任务尝试终止并解除绑定，返回是否成功更新。
    boolean abandonUnpublishedBuilding(String namespace,long jobId,LocalDateTime now);
}
