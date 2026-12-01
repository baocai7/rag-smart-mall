// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 承载品牌操作的应用层输入，供服务执行字段校验、版本检查及持久化。
public record UpdateBrandCommand(
        // 显示名称。
        String name,
        // 是否显式提供描述字段。
        boolean descriptionSpecified,
        // 描述文本。
        String description,
        // 显示排序值。
        Integer sortOrder,
        // 调用方持有的记录版本。
        Long expectedVersion,
        // 命令中的操作者 ID。
        long actorUserId) {
}
