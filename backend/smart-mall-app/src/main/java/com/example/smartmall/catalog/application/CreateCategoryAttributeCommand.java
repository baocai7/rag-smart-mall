// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 承载类目属性绑定操作的应用层输入，供服务执行字段校验、版本检查及持久化。
public record CreateCategoryAttributeCommand(
        // 类目 ID。
        long categoryId,
        // 属性 ID。
        long attributeId,
        // 该属性是否必填。
        boolean required,
        // SKU 记录或查询条件。
        boolean sku,
        // 显示排序值。
        int sortOrder,
        // 命令中的操作者 ID。
        long actorUserId) {
}
