// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入商品详情与索引事件 ID。
import com.example.smartmall.catalog.application.ProductStatusChangeResult;

// 定义对外返回的商品数据结构，转换方法负责将领域结果映射为接口字段。
public record ProductStatusChangeResponse(
        // 商品记录。
        AdminProductDetailResponse product,
        // 本次写入的索引 Outbox 事件 ID。
        String outboxEventId) {

    // 把领域对象的标识、文本、价格和嵌套集合转换为接口响应字段。
    public static ProductStatusChangeResponse from(ProductStatusChangeResult result) {
        // 返回商品接口响应。
        return new ProductStatusChangeResponse(
                // 向当前命令、记录或响应传入商品记录。
                AdminProductDetailResponse.from(result.product()),
                // 向当前命令、记录或响应传入本次写入的索引 Outbox 事件 ID。
                result.outboxEventId());
    }
}
