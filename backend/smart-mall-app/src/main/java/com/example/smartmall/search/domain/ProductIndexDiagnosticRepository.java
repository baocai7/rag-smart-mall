// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入可选结果，明确区分记录存在和缺失。
import java.util.Optional;

/** SQL facts only. A confirmed projection version is not a live Elasticsearch observation. */
// 诊断所需的SQL事实读取端口；已确认投影版本只是数据库记录，不能替代实时ES观察。
public interface ProductIndexDiagnosticRepository {
    // 从SQL核验当前用户具备商品索引诊断权限。
    boolean mayRead(long actor);
    // 读取商品业务状态与版本事实，保留软删除标记用于诊断。
    Optional<ProductState> product(long productId);
    // 只统计商品增量索引任务的最近成功时间，不混用重建发布历史。
    LocalDateTime lastIncrementalSuccessAt(long productId);

    // 商品当前业务版本、已确认投影版本、状态与软删除标记。
    record ProductState(long id, long businessVersion, long confirmedVersion, String status, boolean deleted) { }
}
