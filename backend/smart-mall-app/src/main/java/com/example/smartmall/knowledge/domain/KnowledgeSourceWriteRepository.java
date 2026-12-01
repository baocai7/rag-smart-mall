// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 定义KnowledgeSource的持久化访问契约。
public interface KnowledgeSourceWriteRepository extends KnowledgeSourceDetailRepository {

    // 把知识源变更前后的完整业务快照与实际操作身份写审计。
    void auditSource(long actorId, String actorRole, String traceId, String action,
            // 声明或接收 before：操作前快照；after：操作后快照。
            KnowledgeSourceSummary before, KnowledgeSourceSummary after);

    // 检查商品存在且未被逻辑删除。
    boolean productAvailable(long productId);

    // 把本次分配的标识及业务字段写入对应持久化记录。
    void insert(long id, String sourceCode, Long productId, String sourceType,
            // 声明或接收 title：知识标题；description：知识源说明；createdBy：创建用户标识。
            String title, String description, long createdBy);

    // 在尚未接收版本且乐观锁匹配时调整知识源商品绑定。
    boolean updateProduct(long id, Long productId, int expectedVersion);

    // 判断知识源是否已接收任何内容版本，已接收后禁止改绑基础信息。
    boolean hasVersion(long id);

    // 仅在未接收内容版本时按乐观锁更新知识源类型、标题和说明。
    boolean updateMetadata(long id, String sourceType, String title, String description,
            // 声明或接收 expectedVersion：请求携带的预期乐观锁版本。
            int expectedVersion);

    // 按乐观锁启停知识源，停用时同时阻止未完成索引任务继续。
    boolean updateStatus(long id, String status, int expectedVersion);

    // 停用源时同步终结未完成索引任务并清除租约。
    void failUnfinishedIndexJobs(long sourceId, java.time.LocalDateTime now);
}
