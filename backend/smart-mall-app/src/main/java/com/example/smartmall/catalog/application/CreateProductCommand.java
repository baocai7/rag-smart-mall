// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入有序列表。
import java.util.List;

// 承载商品操作的应用层输入，供服务执行字段校验、版本检查及持久化。
public record CreateProductCommand(
        // 商品编号。
        String productNo,
        // 类目 ID。
        Long categoryId,
        // 品牌 ID。
        Long brandId,
        // 商品标题。
        String title,
        // 商品副标题。
        String subtitle,
        // 商品卖点。
        List<String> sellingPoints,
        // 描述文本。
        String description,
        // 售后服务说明。
        String servicePolicy,
        // 命令中的操作者 ID。
        long actorUserId) {
}
