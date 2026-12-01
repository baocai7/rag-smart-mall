// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入有序列表。
import java.util.List;

// 承载商品操作的应用层输入，供服务执行字段校验、版本检查及持久化。
public record UpdateProductCommand(
        // 类目 ID。
        Long categoryId,
        // 请求是否显式提供了品牌字段。
        boolean brandIdSpecified,
        // 品牌 ID。
        Long brandId,
        // 商品标题。
        String title,
        // 请求是否显式提供了副标题字段。
        boolean subtitleSpecified,
        // 商品副标题。
        String subtitle,
        // 请求是否显式提供了卖点字段。
        boolean sellingPointsSpecified,
        // 商品卖点。
        List<String> sellingPoints,
        // 是否显式提供描述字段。
        boolean descriptionSpecified,
        // 描述文本。
        String description,
        // 请求是否显式提供了服务说明字段。
        boolean servicePolicySpecified,
        // 售后服务说明。
        String servicePolicy,
        // 调用方持有的记录版本。
        long expectedVersion,
        // 命令中的操作者 ID。
        long actorUserId) {
}
