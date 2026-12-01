// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// 封装顾客订单分页，含当前页商品摘要总数及总页数。
public record OrderPage(
        // 声明商品明细集合。
        List<OrderSummary> items,
        // 声明请求页码。
        int page,
        // 声明每页条数。
        int size,
        // 声明符合筛选条件的订单总数。
        long totalElements,
        // 声明订单总页数。
        int totalPages) {

    // 构造记录时校验边界或复制可变数据，保证保存后的快照有效且不受外部修改。
    public OrderPage {
        // 将商品明细集合保存为只读副本，避免调用方修改集合内容。
        items = List.copyOf(items);
    }
}
