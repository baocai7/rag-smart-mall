// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 Optional：集合、可选值及数据校验。
import java.util.Optional;

// 定义KnowledgeVersionLifecycle的持久化访问契约。
public interface KnowledgeVersionLifecycleRepository {
    // 按数据库实时有效用户、角色与权限读取知识发布角色。
    String currentPublisherRole(long actorId);

    // 读取发布所需的版本、知识源乐观锁及已登记片段快照。
    Optional<KnowledgeVersionPublication> findPublication(long versionId);

    // 核对当前状态后激活目标记录。
    KnowledgeVersionActionResult activate(KnowledgeVersionPublication verified, int expectedSourceVersion,
            // 声明或接收 actorId：本次操作用户标识；traceId：请求追踪标识；rollback：是否执行回滚发布；now：当前 UTC 时间；consent：用户对目标、操作及源版本的明确确认。
            long actorId, String traceId, boolean rollback, LocalDateTime now, KnowledgeVersionActionConsent consent);

    // 核实显式确认、当前权限及乐观锁后停用生效版本。
    KnowledgeVersionActionResult disable(long versionId, int expectedSourceVersion,
            // 声明或接收 actorId：本次操作用户标识；traceId：请求追踪标识；now：当前 UTC 时间；consent：用户对目标、操作及源版本的明确确认。
            long actorId, String traceId, LocalDateTime now, KnowledgeVersionActionConsent consent);
}
