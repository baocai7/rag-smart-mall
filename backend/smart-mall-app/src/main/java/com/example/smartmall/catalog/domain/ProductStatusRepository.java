// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入数据库使用的日期时间值。
import java.time.LocalDateTime;
// 引入显式表达可能不存在的结果。
import java.util.Optional;

// 定义商品持久化访问契约，将业务规则与具体 JDBC 实现分离。
public interface ProductStatusRepository {

    // 通过 FOR UPDATE 锁定目标记录，供同一事务内的规则与版本校验使用。
    Optional<LockedProduct> findForUpdate(long productId);

    // 检查商品类目、有效主图与启用 SKU 是否满足上架条件。
    PublicationReadiness publicationReadiness(long productId, long categoryId);

    // 在检查当前权限、状态约束与期望版本后更新商品的启停状态。
    boolean updateStatus(
            // 商品 ID。
            long productId,
            // 目标状态。
            String targetStatus,
            // 调用方持有的记录版本。
            long expectedVersion,
            // 命令中的操作者 ID。
            long actorUserId,
            // 状态变更时间。
            LocalDateTime changedAt);

    // 写入带商品版本的索引 Outbox 事件，与商品修改保持同一事务。
    void appendOutbox(ProductOutboxEvent event);

    // 写入操作者、角色、前后状态与版本的状态审计。
    void appendAudit(ProductStatusAudit audit);

    // 定义已加锁的商品 ID、类目、状态与版本。
    record LockedProduct(
            // 记录标识。
            long id,
            // 类目 ID。
            long categoryId,
            // 状态。
            String status,
            // 记录版本。
            long version) {
    }

    // 定义类目启用、主图有效与存在启用 SKU 三项条件。
    record PublicationReadiness(
            // 商品所属类目是否启用。
            boolean categoryEnabled,
            // 是否有有效的主图。
            boolean mainImageActive,
            // 是否存在启用的 SKU。
            boolean sellableSkuPresent) {

        // 类目启用、主图有效且存在启用 SKU 时，才判定商品具备上架条件。
        public boolean ready() {
            // 返回类目启用、主图有效且有启用 SKU 三项全部成立的上架就绪结果。
            return categoryEnabled && mainImageActive && sellableSkuPresent;
        }
    }

    // 定义包含商品版本与目标索引状态的 Outbox 事件。
    record ProductOutboxEvent(
            // 索引事件 ID。
            String eventId,
            // 商品 ID。
            long productId,
            // 事件对应的商品版本。
            long aggregateVersion,
            // 索引事件类型。
            String eventType,
            // 索引事件的 JSON 载荷。
            String payloadJson,
            // 创建时间。
            LocalDateTime createdAt) {
    }

    // 定义记录操作者、角色、前后状态和版本的审计数据。
    record ProductStatusAudit(
            // 链路追踪 ID。
            String traceId,
            // 命令中的操作者 ID。
            long actorUserId,
            // 审计使用的角色编码。
            String actorRoleCode,
            // 商品 ID。
            long productId,
            // 变更前的状态。
            String beforeStatus,
            // 变更后的状态。
            String afterStatus,
            // 变更前的版本。
            long beforeVersion,
            // 变更后的版本。
            long afterVersion,
            // 创建时间。
            LocalDateTime createdAt) {
    }
}
