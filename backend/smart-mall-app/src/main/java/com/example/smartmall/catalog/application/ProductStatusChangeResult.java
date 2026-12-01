// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入商品完整详情。
import com.example.smartmall.catalog.domain.ManagedProductDetail;

// 保存商品相关的不可变字段，作为目录业务各层之间传递的数据载体。
public record ProductStatusChangeResult(
        // 商品记录。
        ManagedProductDetail product,
        // 本次写入的索引 Outbox 事件 ID。
        String outboxEventId) {
}
