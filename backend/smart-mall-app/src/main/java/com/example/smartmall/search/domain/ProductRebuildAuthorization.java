// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

/** Repair authority is evaluated only for persisted repair jobs, never for full rebuilds or cleanup. */
// 重建执行权限规则：平台管理权限可执行全部任务，商品修复权限只可用于持久化的定点修复任务。
public final class ProductRebuildAuthorization {
    // 注入ProductRebuildAuthorization所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    private ProductRebuildAuthorization() { }
    // 平台维护权限允许执行；商品修复权限只对已经确认是修复任务的记录生效。
    public static boolean mayExecute(ProductRebuildRepository repository,ProductRebuildJob job,long actor) {
        // 返回本步骤结果：平台维护权限允许执行；商品修复权限只对已经确认是修复任务的记录生效。
        return repository.mayManage(actor) || job.isRepair() && repository.mayRepair(actor);
    }
}
