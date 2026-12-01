// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 承载商品媒体操作的应用层输入，供服务执行字段校验、版本检查及持久化。
public record CreateProductMediaCommand(
        // 文件 ID。
        long fileId,
        // 媒体类型。
        String mediaType,
        // 是否作为商品主图。
        boolean main,
        // 显示排序值。
        int sortOrder,
        // 媒体替代说明。
        String altText,
        // 调用方持有的商品版本。
        long expectedProductVersion,
        // 命令中的操作者 ID。
        long actorUserId) {
}
