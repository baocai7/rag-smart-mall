// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;

// 搜索统计日志的不可变分页结果。
public record SearchAnalyticsPage(List<SearchAnalyticsEntry> items, long total, int page, int size) {
    // 创建不可变值对象时规范化输入并校验本模型的不变量，集合使用防御性副本。
    public SearchAnalyticsPage {
        // 将结果列表保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        items = List.copyOf(items);
    }
}
