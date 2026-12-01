// 商品目录模块的数据库与缓存实现包。
package com.example.smartmall.catalog.infrastructure;

// 引入MyBatis-Plus 业务主键生成器。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductStatusRepository;
// 引入JSON 编解码失败处理。
import com.fasterxml.jackson.core.JsonProcessingException;
// 引入JSON 编解码。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入数据库使用的日期时间值。
import java.time.LocalDateTime;
// 引入有序列表。
import java.util.List;
// 引入键值映射。
import java.util.Map;
// 引入显式表达可能不存在的结果。
import java.util.Optional;
// 引入参数化 JDBC 查询和写入。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入Spring 仓储组件注册注解。
import org.springframework.stereotype.Repository;

// 注册为 Spring 仓储组件，承接目录持久化访问。
@Repository
// 持久化商品状态流转，读取上架前置条件，并写入商品索引 Outbox 及状态变更审计。
public class JdbcProductStatusRepository implements ProductStatusRepository {

    // 带参数绑定的 JDBC 执行器。
    private final JdbcTemplate jdbcTemplate;
    // JSON 序列化与解析工具。
    private final ObjectMapper objectMapper;

    // 注入商品处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public JdbcProductStatusRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        // 保存注入的带参数绑定的 JDBC 执行器。
        this.jdbcTemplate = jdbcTemplate;
        // 保存注入的JSON 序列化与解析工具。
        this.objectMapper = objectMapper;
    }

    // 实现接口约定的目录操作。
    @Override
    // 通过 FOR UPDATE 锁定目标记录，供同一事务内的规则与版本校验使用。
    public Optional<LockedProduct> findForUpdate(long productId) {
        // 设置数据库查询得到的行：执行参数化 SQL，并把结果行映射为目录数据。
        List<LockedProduct> rows = jdbcTemplate.query("""
                SELECT id, category_id, status, version
                FROM mall_product
                WHERE id = ? AND deleted_at IS NULL
                FOR UPDATE
                """, (resultSet, rowNumber) -> new LockedProduct(
                resultSet.getLong("id"),
                resultSet.getLong("category_id"),
                resultSet.getString("status"),
                resultSet.getLong("version")), productId);
        // 返回空结果或包含首条数据库记录的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现接口约定的目录操作。
    @Override
    // 检查商品类目、有效主图与启用 SKU 是否满足上架条件。
    public PublicationReadiness publicationReadiness(long productId, long categoryId) {
        // 返回执行参数化单值查询，读取数量或存在性结果。
        return jdbcTemplate.queryForObject("""
                SELECT
                  EXISTS(
                    SELECT 1 FROM mall_category c
                    WHERE c.id = ? AND c.status = 'ENABLED' AND c.deleted_at IS NULL
                  ) AS category_enabled,
                  EXISTS(
                    SELECT 1
                    FROM mall_product_media pm
                    JOIN sys_file_object f ON f.id = pm.file_id
                    WHERE pm.product_id = ? AND pm.is_main = 1 AND pm.media_type = 'IMAGE'
                      AND f.status = 'ACTIVE' AND f.biz_type = 'PRODUCT_MEDIA'
                      AND f.content_type LIKE 'image/%' AND f.deleted_at IS NULL
                  ) AS main_image_active,
                  EXISTS(
                    SELECT 1 FROM mall_sku s
                    WHERE s.product_id = ? AND s.status = 'ENABLED' AND s.deleted_at IS NULL
                  ) AS sellable_sku_present
                """, (resultSet, rowNumber) -> new PublicationReadiness(
                resultSet.getBoolean("category_enabled"),
                resultSet.getBoolean("main_image_active"),
                resultSet.getBoolean("sellable_sku_present")),
                categoryId, productId, productId);
    }

    // 实现接口约定的目录操作。
    @Override
    // 用 ID 与期望版本条件更新商品状态，并增加记录版本。
    public boolean updateStatus(long productId, String targetStatus, long expectedVersion,
            // 命令中的操作者 ID。
            long actorUserId, LocalDateTime changedAt) {
        // 返回执行参数化写入，并用影响行数判断是否成功。
        return jdbcTemplate.update("""
                UPDATE mall_product
                SET status = ?, version = version + 1, updated_by = ?,
                    published_at = CASE
                      WHEN ? = 'ON_SALE' THEN COALESCE(published_at, ?)
                      ELSE published_at
                    END
                WHERE id = ? AND version = ? AND deleted_at IS NULL
                """, targetStatus, actorUserId, targetStatus, changedAt,
                // 绑定剩余字段、目标 ID 和期望版本；只有恰好修改一行才表示写入成功。
                productId, expectedVersion) == 1;
    }

    // 实现接口约定的目录操作。
    @Override
    // 写入带商品版本的索引 Outbox 事件，与商品修改保持同一事务。
    public void appendOutbox(ProductOutboxEvent event) {
        // 核验关键写入恰好影响一行，避免索引事件或审计记录丢失。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO ops_outbox_event
                  (id, event_id, aggregate_type, aggregate_id, aggregate_version,
                   event_type, payload_json, status, next_attempt_at, created_at, updated_at)
                VALUES (?, ?, 'PRODUCT', ?, ?, ?, CAST(? AS JSON), 'NEW', ?, ?, ?)
                """, IdWorker.getId(), event.eventId(), event.productId(),
                // 向当前命令、记录或响应传入事件对应的商品版本、索引事件类型、索引事件的 JSON 载荷。
                event.aggregateVersion(), event.eventType(), event.payloadJson(),
                // 向当前命令、记录或响应传入创建时间。
                event.createdAt(), event.createdAt(), event.createdAt()), "product outbox event");
    }

    // 实现接口约定的目录操作。
    @Override
    // 写入操作者、角色、前后状态与版本的状态审计。
    public void appendAudit(ProductStatusAudit audit) {
        // 核验关键写入恰好影响一行，避免索引事件或审计记录丢失。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO sys_audit_log
                  (id, trace_id, actor_user_id, actor_role_code, action_code,
                   target_type, target_id, result_code, before_json, after_json, created_at)
                VALUES (?, ?, ?, ?, 'PRODUCT_STATUS_CHANGED', 'MALL_PRODUCT', ?,
                        'SUCCESS', CAST(? AS JSON), CAST(? AS JSON), ?)
                """, IdWorker.getId(), audit.traceId(), audit.actorUserId(),
                // 向当前命令、记录或响应传入审计使用的角色编码、商品 ID。
                audit.actorRoleCode(), Long.toUnsignedString(audit.productId()),
                // 向当前命令、记录或响应传入变更前的状态、变更前的版本。
                auditJson(audit.beforeStatus(), audit.beforeVersion()),
                // 向当前命令、记录或响应传入变更后的状态、变更后的版本、创建时间。
                auditJson(audit.afterStatus(), audit.afterVersion()), audit.createdAt()),
                "product status audit");
    }

    // 把状态与版本编码为审计记录中的 JSON 快照。
    private String auditJson(String status, long version) {
        // 执行可能失败的解析、读取或编码，并在异常分支保持明确的失败语义。
        try {
            // 返回将当前结构编码成 JSON 字符串。
            return objectMapper.writeValueAsString(Map.of(
                    "status", status,
                    "version", version));
        // JSON 编解码失败不能产生完整目录数据，按内部错误终止。
        } catch (JsonProcessingException exception) {
            // 抛出错误：目录数据或内部处理状态不一致。
            throw new IllegalStateException("Product status audit JSON could not be serialized", exception);
        }
    }

    // 要求写入恰好影响一行，否则中止事务，避免事件或审计悄悄丢失。
    private void requireSingleRow(int affectedRows, String operation) {
        // 本次关键写入没有恰好影响一行，中止以防事件或审计遗漏。
        if (affectedRows != 1) {
            // 抛出错误：目录数据或内部处理状态不一致。
            throw new IllegalStateException("Expected one row while writing " + operation);
        }
    }
}
