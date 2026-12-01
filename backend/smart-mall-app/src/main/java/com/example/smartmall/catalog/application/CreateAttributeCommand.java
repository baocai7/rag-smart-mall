// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入有序列表。
import java.util.List;

// 承载属性操作的应用层输入，供服务执行字段校验、版本检查及持久化。
public record CreateAttributeCommand(
        // 业务编码。
        String code,
        // 显示名称。
        String name,
        // 属性值类型。
        String valueType,
        // 数值属性单位。
        String unit,
        // 允许的属性选项。
        List<String> options,
        // 命令中的操作者 ID。
        long actorUserId) {
}
