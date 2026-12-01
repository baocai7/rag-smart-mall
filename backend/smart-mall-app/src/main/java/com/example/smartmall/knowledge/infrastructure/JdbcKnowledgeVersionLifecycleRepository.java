// 知识管理模块：数据库和外部依赖适配。
package com.example.smartmall.knowledge.infrastructure;

// 引入 IdWorker：数据库记录唯一标识生成。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 *：知识模块领域模型与持久化端口。
import com.example.smartmall.knowledge.domain.*;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 HexFormat：集合、可选值及数据校验。
import java.util.HexFormat;
// 引入 Optional：集合、可选值及数据校验。
import java.util.Optional;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：Spring 组件注册。
import org.springframework.stereotype.Repository;
// 引入 Isolation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Isolation;
// 引入 Propagation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

// 注册数据库适配器并应用持久化异常转换。
@Repository
// 在当前发布权限和源乐观锁保护的短事务内切换唯一生效版本，并记录用户明确确认的审计。
public class JdbcKnowledgeVersionLifecycleRepository implements KnowledgeVersionLifecycleRepository {
    // 声明或接收 jdbc：JDBC 数据库访问器。
    private final JdbcTemplate jdbc;

    // 构造JdbcKnowledgeVersionLifecycleRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcKnowledgeVersionLifecycleRepository(JdbcTemplate jdbc) {
        // 保存构造依赖：JDBC 数据库访问器。
        this.jdbc = jdbc;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 按数据库实时有效用户、角色与权限读取知识发布角色。
    public String currentPublisherRole(long actorId) {
        // 从 sys_user、sys_user_role、sys_role、sys_role_permission 查询当前业务事实，使用占位符限定目标范围；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return jdbc.query("""
                SELECT r.role_code FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id = u.id
                  JOIN sys_role r ON r.id = ur.role_id AND r.status = 'ACTIVE'
                 WHERE u.id = ? AND u.status = 'ACTIVE' AND u.deleted_at IS NULL
                   AND r.role_code IN ('PLATFORM_ADMIN', 'PRODUCT_OPERATOR')
                   AND EXISTS (SELECT 1 FROM sys_user_role granted
                     JOIN sys_role gr ON gr.id = granted.role_id AND gr.status = 'ACTIVE'
                     JOIN sys_role_permission rp ON rp.role_id = gr.id
                     JOIN sys_permission p ON p.id = rp.permission_id
                     WHERE granted.user_id = u.id AND p.permission_code = 'knowledge:manage')
                 ORDER BY CASE r.role_code WHEN 'PLATFORM_ADMIN' THEN 0 ELSE 1 END LIMIT 1
                """, rs -> rs.next() ? rs.getString(1) : null, actorId);
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 读取发布所需的版本、知识源乐观锁及已登记片段快照。
    public Optional<KnowledgeVersionPublication> findPublication(long versionId) {
        // 从 ops_index_job、ai_knowledge_version、ai_knowledge_source 查询当前业务事实，使用占位符限定目标范围；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        var versions = jdbc.query("""
                SELECT v.id, v.source_id, s.version, v.status, s.status AS source_status, v.chunk_count,
                       (SELECT j.target_version FROM ops_index_job j
                         WHERE j.knowledge_version_id = v.id AND j.job_type = 'KNOWLEDGE_INDEX'
                           AND j.status = 'SUCCEEDED' AND j.stage = 'DONE'
                         ORDER BY j.finished_at DESC, j.id DESC LIMIT 1) AS index_version
                FROM ai_knowledge_version v JOIN ai_knowledge_source s ON s.id = v.source_id
                WHERE v.id = ? AND s.deleted_at IS NULL
                """, (rs, row) -> new KnowledgeVersionPublication(rs.getLong("id"), rs.getLong("source_id"),
                        // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                        rs.getInt("version"), rs.getString("status"), rs.getString("source_status"),
                        // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                        rs.getInt("index_version"), rs.getInt("chunk_count"), java.util.List.of()), versionId);
        // 根据知识版本仓储或查询结果判断是否进入本分支（versions.isEmpty()) return Optional.empty();）；满足时返回Optional.empty()。
        if (versions.isEmpty()) return Optional.empty();
        // 计算并保存 version（版本信息）：versions.getFirst()（知识版本仓储或查询结果）。
        var version = versions.getFirst();
        // 从 ai_knowledge_chunk 查询当前业务事实，使用占位符限定目标范围。SQL 文本块保持原样。
        var chunks = jdbc.query("""
                SELECT chunk_no, page_from, page_to, token_count, content_hash, es_doc_id
                FROM ai_knowledge_chunk WHERE knowledge_version_id = ? AND source_id = ? AND status = 'INDEXED'
                ORDER BY chunk_no
                """, (rs, row) -> new KnowledgeIndexedChunk(rs.getInt("chunk_no"),
                        // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                        rs.getObject("page_from", Integer.class), rs.getObject("page_to", Integer.class),
                        // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                        rs.getInt("token_count"), HexFormat.of().formatHex(rs.getBytes("content_hash")),
                        // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                        rs.getString("es_doc_id")), versionId, version.sourceId());
        // 返回Optional.of(new KnowledgeVersionPublication(version.versionId(), version.sourceId()（版本信息、知识版本标识、知识源标识）。
        return Optional.of(new KnowledgeVersionPublication(version.versionId(), version.sourceId(),
                // 传入版本信息的知识源乐观锁版本，供当前对象映射或边界校验使用。
                version.sourceVersion(), version.status(), version.sourceStatus(), version.indexVersion(),
                // 传入版本信息的知识片段数量，供当前对象映射或边界校验使用。
                version.chunkCount(), chunks));
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 使用独立短事务，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 锁定知识源并核对已验证快照，停用旧版本、激活目标、递增源版本并写审计，全部原子提交。
    public KnowledgeVersionActionResult activate(KnowledgeVersionPublication verified, int expectedSourceVersion,
            // 声明或接收 actorId：本次操作用户标识；traceId：请求追踪标识；rollback：是否执行回滚发布；now：当前 UTC 时间；consent：用户对目标、操作及源版本的明确确认。
            long actorId, String traceId, boolean rollback, LocalDateTime now, KnowledgeVersionActionConsent consent) {
        // 要求用户确认与本次目标版本、源版本和操作完全一致。
        requireConsent(consent,verified.versionId(),expectedSourceVersion,rollback?KnowledgeVersionActionConsent.Operation.ROLLBACK:KnowledgeVersionActionConsent.Operation.PUBLISH);
        // 重新读取有效发布角色并拒绝已经撤销的授权。
        requirePublisher(actorId);
        // 计算并保存 current（本次读取的当前状态）：verified中的知识版本标识。
        var current = requireFound(verified.versionId(), actorId);
        // 锁定知识源并核对乐观锁版本和按需启用状态。
        lockSource(verified.sourceId(), expectedSourceVersion, true, actorId);
        // 根据是否执行回滚发布判断是否进入本分支（!verified.equals(current) || !(rollback ? "DISABLED" : "INDEXING").equals(current.status()))）。
        if (!verified.equals(current) || !(rollback ? "DISABLED" : "INDEXING").equals(current.status())) {
            // 当前状态、身份快照或并发版本不符合预期的冲突错误。
            throw conflict();
        }
        // 计算并保存 active（active）：参数化 SQL 查询所得业务记录。
        var active = jdbc.query("SELECT id FROM ai_knowledge_version WHERE source_id = ? AND status = 'ACTIVE' FOR UPDATE",
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                (rs, row) -> rs.getLong(1), current.sourceId());
        // 计算并保存 previous（先前生效的版本）：空内容检查（active.isEmpty() ? null : active.getFirst()）。
        Long previous = active.isEmpty() ? null : active.getFirst();
        // 根据先前生效的版本判断是否进入本分支（previous != null)）。
        if (previous != null) {
            // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
            jdbc.update("UPDATE ai_knowledge_version SET status = 'DISABLED', disabled_at = ?, updated_at = ? WHERE id = ?",
                    // 声明或接收 now：当前 UTC 时间。
                    now, now, previous);
        }
        // 按身份和预期状态条件更新 ai_knowledge_version，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        if (jdbc.update("""
                UPDATE ai_knowledge_version SET status = 'ACTIVE', published_by = ?, published_at = ?,
                    disabled_at = NULL, updated_at = ? WHERE id = ? AND status = ?
                """, actorId, now, now, current.versionId(), current.status()) != 1) throw conflict();
        // 以预期乐观锁为条件将知识源版本递增一次。
        bumpSource(current.sourceId(), expectedSourceVersion);
        // 将明确操作、实际角色及状态变化写入审计记录。
        audit(current.versionId(), actorId, requirePublisher(actorId), traceId,
                // 根据是否回滚选择准确审计动作码，避免把回滚写成普通发布。
                rollback ? "KNOWLEDGE_VERSION_ROLLBACK" : "KNOWLEDGE_VERSION_PUBLISHED",
                // 传入本次读取的当前状态的业务状态，供当前对象映射或边界校验使用。
                current.status(), "ACTIVE", expectedSourceVersion, previous, now, consent);
        // 返回版本变更后的生效状态、知识源新乐观锁版本及被替换版本。
        return new KnowledgeVersionActionResult(current.versionId(), current.sourceId(), "ACTIVE",
                // 为当前构造或调用提供预期知识源乐观锁版本、先前生效的版本。
                expectedSourceVersion + 1, previous);
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 使用独立短事务，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 核实显式确认、当前权限及乐观锁后停用生效版本。
    public KnowledgeVersionActionResult disable(long versionId, int expectedSourceVersion,
            // 声明或接收 actorId：本次操作用户标识；traceId：请求追踪标识；now：当前 UTC 时间；consent：用户对目标、操作及源版本的明确确认。
            long actorId, String traceId, LocalDateTime now, KnowledgeVersionActionConsent consent) {
        // 要求用户确认与本次目标版本、源版本和操作完全一致。
        requireConsent(consent,versionId,expectedSourceVersion,KnowledgeVersionActionConsent.Operation.DISABLE);
        // 重新读取有效发布角色并拒绝已经撤销的授权。
        requirePublisher(actorId);
        // 计算并保存 initial（initial）：requireFound(versionId, actorId)（知识版本标识、本次操作用户标识）。
        var initial = requireFound(versionId, actorId);
        // 锁定知识源并核对乐观锁版本和按需启用状态。
        lockSource(initial.sourceId(), expectedSourceVersion, false, actorId);
        // 计算并保存 current（本次读取的当前状态）：requireFound(versionId, actorId)（知识版本标识、本次操作用户标识）。
        var current = requireFound(versionId, actorId);
        // 根据本次读取的当前状态判断是否进入本分支（!"ACTIVE".equals(current.status())）；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
        if (!"ACTIVE".equals(current.status())) throw conflict();
        // 根据业务状态判断是否进入本分支（jdbc.update("UPDATE ai_knowledge_version SET status = 'DISABLED', disabled_at = ?, updated_at = ? WHERE id = ? AND status = 'ACTIVE'",）。
        if (jdbc.update("UPDATE ai_knowledge_version SET status = 'DISABLED', disabled_at = ?, updated_at = ? WHERE id = ? AND status = 'ACTIVE'",
                // 计算并保存 now（当前 UTC 时间）：1) throw conflict()。
                now, now, versionId) != 1) throw conflict();
        // 以预期乐观锁为条件将知识源版本递增一次。
        bumpSource(current.sourceId(), expectedSourceVersion);
        // 将明确操作、实际角色及状态变化写入审计记录。
        audit(versionId, actorId, requirePublisher(actorId), traceId, "KNOWLEDGE_VERSION_DISABLED", "ACTIVE", "DISABLED",
                // 声明 null，承载当前方法或结果结构的对应业务数据。
                expectedSourceVersion, null, now, consent);
        // 返回版本变更后的生效状态、知识源新乐观锁版本及被替换版本。
        return new KnowledgeVersionActionResult(versionId, current.sourceId(), "DISABLED", expectedSourceVersion + 1, null);
    }

    // 要求用户确认与本次目标版本、源版本和操作完全一致。
    private void requireConsent(KnowledgeVersionActionConsent consent,long id,int sourceVersion,KnowledgeVersionActionConsent.Operation operation){
        // 根据用户对目标、操作及源版本的明确确认判断是否进入本分支（consent==null）；条件触发则参数格式或边界不符合接口约定。
        if(consent==null)throw new ApiException(ErrorCode.VALIDATION_FAILED,"Explicit knowledge action confirmation is required.");
        // 要求明确确认中的目标、源版本和动作与本次请求完全一致。
        consent.requireMatches(id,sourceVersion,operation);
    }
    // 重新读取有效发布角色并拒绝已经撤销的授权。
    private String requirePublisher(long actorId) {
        // 计算并保存 role（当前有效角色）：currentPublisherRole(actorId)（本次操作用户标识）。
        String role = currentPublisherRole(actorId);
        // 根据当前有效角色判断是否进入本分支（role == null)）。
        if (role == null) {
            // 当前数据库有效权限不足。
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Current knowledge publication permission is required.");
        }
        // 返回当前有效角色。
        return role;
    }

    // 查询发布目标，未找到前仍复核当前发布权限。
    private KnowledgeVersionPublication requireFound(long versionId, long actorId) {
        // 计算并保存 found（目标查询结果）：findPublication(versionId)（知识版本标识）。
        var found = findPublication(versionId);
        // 根据目标查询结果判断是否进入本分支（found.isEmpty())）。
        if (found.isEmpty()) {
            // 重新读取有效发布角色并拒绝已经撤销的授权。
            requirePublisher(actorId);
            // 当前授权范围中未找到目标的业务错误。
            throw notFound();
        }
        // 返回打开私有对象输入流，调用者负责关闭。
        return found.get();
    }

    // 锁定知识源并核对乐观锁版本和按需启用状态。
    private void lockSource(long sourceId, int expectedVersion, boolean requireEnabled, long actorId) {
        // 知识源乐观锁版本必须与请求快照一致。
        if (expectedVersion < 0 || expectedVersion == Integer.MAX_VALUE) {
            // 参数格式或边界不符合接口约定。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Source version is outside the supported update range.");
        }
        // 计算并保存 sources（知识源查询结果）：参数化 SQL 查询所得业务记录。
        var sources = jdbc.query("SELECT version, status FROM ai_knowledge_source WHERE id = ? AND deleted_at IS NULL FOR UPDATE",
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                (rs, row) -> new SourceState(rs.getInt(1), rs.getString(2)), sourceId);
        // 根据知识源查询结果判断是否进入本分支（sources.isEmpty())）。
        if (sources.isEmpty()) {
            // 重新读取有效发布角色并拒绝已经撤销的授权。
            requirePublisher(actorId);
            // 当前授权范围中未找到目标的业务错误。
            throw notFound();
        }
        // 计算并保存 source（来源数据）：sources.getFirst()（知识源查询结果）。
        var source = sources.getFirst();
        // 知识源乐观锁版本必须与请求快照一致；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
        if (source.version() != expectedVersion || (requireEnabled && !"ENABLED".equals(source.status()))) throw conflict();
    }

    // 以预期乐观锁为条件将知识源版本递增一次。
    private void bumpSource(long sourceId, int expectedVersion) {
        // 根据版本信息判断是否进入本分支（jdbc.update("UPDATE ai_knowledge_source SET version = version + 1 WHERE id = ? AND version = ?",）。
        if (jdbc.update("UPDATE ai_knowledge_source SET version = version + 1 WHERE id = ? AND version = ?",
                // 计算并保存 expectedVersion（请求携带的预期乐观锁版本）：1) throw conflict()。
                sourceId, expectedVersion) != 1) throw conflict();
    }

    // 将明确操作、实际角色及状态变化写入审计记录。
    private void audit(long versionId, long actorId, String role, String traceId, String action,
            // 声明或接收 before：操作前快照；after：操作后快照；sourceVersion：知识源乐观锁版本；previous：先前生效的版本；now：当前 UTC 时间；consent：用户对目标、操作及源版本的明确确认。
            String before, String after, int sourceVersion, Long previous, LocalDateTime now, KnowledgeVersionActionConsent consent) {
        // 按身份和预期状态条件更新 sys_audit_log，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbc.update("""
                INSERT INTO sys_audit_log
                    (id, trace_id, actor_user_id, actor_role_code, action_code, target_type, target_id,
                     result_code, before_json, after_json, created_at)
                VALUES (?, ?, ?, ?, ?, 'AI_KNOWLEDGE_VERSION', ?, 'SUCCESS',
                    JSON_OBJECT('status', ?, 'sourceVersion', ?),
                    JSON_OBJECT('status', ?, 'sourceVersion', ?, 'replacedVersionId', ?, 'confirmedAction', ?, 'confirmationSha256', ?, 'reason', ?, 'reasonSha256', ?), ?)
                """, IdWorker.getId(), traceId, actorId, role, action, Long.toUnsignedString(versionId),
                // 声明或接收 sourceVersion：知识源乐观锁版本。
                before, sourceVersion, after, sourceVersion + 1,
                // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段将明确操作、实际角色及状态变化写入审计记录。
                previous == null ? null : Long.toUnsignedString(previous), consent.operation().name(),consent.confirmationSha256(),consent.reason(),consent.reasonSha256(),now);
    }

    // 构造当前授权范围中未找到目标的业务错误。
    private ApiException notFound() {
        // 授权范围内未找到目标。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge version was not found.");
    }
    // 构造当前状态、身份快照或并发版本不符合预期的冲突错误。
    private ApiException conflict() {
        // 当前状态或并发版本与预期不符。
        return new ApiException(ErrorCode.STATE_CONFLICT, "Knowledge version or source changed, or is not eligible for this operation.");
    }
    // 知识源乐观锁与启停状态快照。
    private record SourceState(int version, String status) {
    }
}
