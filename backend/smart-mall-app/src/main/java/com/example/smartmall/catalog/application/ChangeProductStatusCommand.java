// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入去重集合。
import java.util.Set;

// 承载商品操作的应用层输入，供服务执行字段校验、版本检查及持久化。
public record ChangeProductStatusCommand(
        // 目标状态。
        String targetStatus,
        // 调用方持有的记录版本。
        long expectedVersion,
        // 命令中的操作者 ID。
        long actorUserId,
        // 操作者角色集合。
        Set<String> actorRoles) {

    // 构造记录时复制其中的集合，防止外部修改影响已生成的目录结果。
    public ChangeProductStatusCommand {
        // 设置操作者角色集合：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
        actorRoles = actorRoles == null ? Set.of() : Set.copyOf(actorRoles);
    }
}
