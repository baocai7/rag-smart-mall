// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 搜索日志查询及当前管理权限核验的存储端口。
public interface SearchAnalyticsRepository {
    // 从SQL核验用户、角色及所需权限当前都有效。
    boolean mayManage(long actor);
    // 应用已验证筛选条件查询总数与当前页，并返回管理端分页模型。
    SearchAnalyticsPage findPage(SearchAnalyticsQuery query);
}
