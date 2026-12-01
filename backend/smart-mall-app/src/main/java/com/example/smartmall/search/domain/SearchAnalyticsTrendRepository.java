// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入LocalDate，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDate;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;

// 按日期聚合搜索统计并核验管理权限的存储端口。
public interface SearchAnalyticsTrendRepository {
    // 从SQL核验用户、角色及所需权限当前都有效。
    boolean mayManage(long actor);
    // 按日期聚合搜索结果和耗时，范围使用起日零点到结束日次日零点。
    List<SearchAnalyticsTrendPoint> findDailyTrends(LocalDate from, LocalDate to);
}
