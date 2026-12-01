// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

// 引入 OrderPage，用于封装顾客订单分页，含当前页商品摘要总数及总页数。
import com.example.smartmall.trade.domain.OrderPage;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// OrderPageResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
public record OrderPageResponse(
        // 声明商品明细集合。
        List<OrderSummaryResponse> items,
        // 声明请求页码。
        int page,
        // 声明每页条数。
        int size,
        // 声明符合筛选条件的订单总数。
        long totalElements,
        // 声明订单总页数。
        int totalPages) {

    // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
    static OrderPageResponse from(OrderPage page) {
        // 组装并返回OrderPageResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
        return new OrderPageResponse(
                // 在当前参数位置传入按声明方法逐项转换page.items().stream().map(OrderSummaryResponse数据。
                page.items().stream().map(OrderSummaryResponse::from).toList(),
                // 在当前参数位置传入请求页码中的请求页码。
                page.page(),
                // 在当前参数位置传入请求页码中的每页条数。
                page.size(),
                // 在当前参数位置传入请求页码中的符合筛选条件的订单总数。
                page.totalElements(),
                // 在当前参数位置传入请求页码中的订单总页数。
                page.totalPages());
    }
}
