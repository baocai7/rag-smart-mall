// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 承载类目操作的应用层输入，供服务执行字段校验、版本检查及持久化。
public record UpdateCategoryStatusCommand(boolean enabled, Long expectedVersion, long actorUserId) {
}
