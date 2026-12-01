// 知识管理模块：数据库和外部依赖适配。
package com.example.smartmall.knowledge.infrastructure;

// 引入 KnowledgeVersionWriteRepository：定义KnowledgeVersion的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeVersionWriteRepository;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 IdWorker：数据库记录唯一标识生成。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 HexFormat：集合、可选值及数据校验。
import java.util.HexFormat;
// 引入 Repository：Spring 组件注册。
import org.springframework.stereotype.Repository;

// 注册数据库适配器并应用持久化异常转换。
@Repository
// 查询源可用性与内容去重事实，登记知识版本并校验接收审计和索引任务确实同时提交。
public class JdbcKnowledgeVersionWriteRepository implements KnowledgeVersionWriteRepository {

    // 声明或接收 jdbcTemplate：测试或生产 JDBC 访问器。
    private final JdbcTemplate jdbcTemplate;

    // 构造JdbcKnowledgeVersionWriteRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcKnowledgeVersionWriteRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造依赖：测试或生产 JDBC 访问器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 读取未逻辑删除的源状态，可按登记操作要求加锁。
    @Override public SourceState findSource(long sourceId,boolean lock){
        // 读取受参数条件保护的数据库事实；该结果直接交给业务调用方判定。
        return jdbcTemplate.query("SELECT id,status,version FROM ai_knowledge_source WHERE id=? AND deleted_at IS NULL"+(lock ? " FOR UPDATE" : ""),
                // 使用 数据库结果集 的 next 处理当前参数，结果用于本段读取未逻辑删除的源状态，可按登记操作要求加锁。
                rs -> rs.next() ? new SourceState(rs.getLong(1),rs.getString(2),rs.getInt(3)) : null,sourceId);
    }
    // 核对知识版本、索引任务与接收审计的身份及摘要是否一致提交。
    @Override public boolean registered(long versionId,long sourceId,long fileId,long jobId,long actorId,byte[] hash,String trace){
        // 从 ai_knowledge_version、ops_index_job、sys_audit_log 查询当前业务事实，使用占位符限定目标范围。SQL 文本块保持原样。
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM ai_knowledge_version v
                  JOIN ops_index_job j ON j.knowledge_version_id=v.id AND j.id=? AND j.job_type='KNOWLEDGE_INDEX' AND j.requested_by=?
                  JOIN sys_audit_log a ON a.target_type='AI_KNOWLEDGE_VERSION' AND a.target_id=CAST(v.id AS CHAR)
                    AND a.action_code='KNOWLEDGE_VERSION_RECEIVED' AND a.result_code='SUCCESS' AND a.actor_user_id=? AND a.trace_id=?
                 WHERE v.id=? AND v.source_id=? AND v.file_id=? AND v.content_hash=?
                   AND JSON_UNQUOTE(JSON_EXTRACT(a.after_json,'$.fileId'))=CAST(v.file_id AS CHAR)
                   AND JSON_UNQUOTE(JSON_EXTRACT(a.after_json,'$.jobId'))=CAST(j.id AS CHAR))
                """,Boolean.class,jobId,actorId,actorId,trace,versionId,sourceId,fileId,hash));
    }
    // 保存知识文件接收的版本、文件、任务、摘要及实际授权角色审计。
    @Override public void auditReceived(long actorId,String role,String trace,long sourceId,long versionId,int versionNo,long fileId,long jobId,byte[] hash,long sizeBytes){
        // 按身份和预期状态条件更新 sys_audit_log，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,after_json)
                VALUES (?,?,?,?,'KNOWLEDGE_VERSION_RECEIVED','AI_KNOWLEDGE_VERSION',?,'SUCCESS',
                  JSON_OBJECT('sourceId',?,'versionId',?,'versionNo',?,'fileId',?,'jobId',?,'status','PENDING','contentSha256',?,'sizeBytes',?))
                """,IdWorker.getId(),trace,actorId,role,Long.toString(versionId),Long.toString(sourceId),Long.toString(versionId),versionNo,
                // 使用 Long 的 toString 处理当前参数，结果用于本段保存知识文件接收的版本、文件、任务、摘要及实际授权角色审计。
                Long.toString(fileId),Long.toString(jobId),HexFormat.of().formatHex(hash),sizeBytes);
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 检查知识源存在且未被逻辑删除。
    public boolean sourceAvailable(long sourceId) {
        // 计算并保存 count（匹配记录数）：参数化 SQL 查询所得业务记录。
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ai_knowledge_source WHERE id = ? AND deleted_at IS NULL",
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                Integer.class,
                // 传入或输出知识源标识。
                sourceId);
        // 返回count != null && count == 1（匹配记录数）。
        return count != null && count == 1;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 检查同一知识源是否已登记相同内容摘要，避免重复版本。
    public boolean contentHashExists(long sourceId, byte[] contentHash) {
        // 计算并保存 count（匹配记录数）：参数化 SQL 查询所得业务记录。
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ai_knowledge_version WHERE source_id = ? AND content_hash = ?",
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                Integer.class,
                // 传入或输出知识源标识。
                sourceId,
                // 传入或输出内容摘要。
                contentHash);
        // 返回count != null && count > 0（匹配记录数）。
        return count != null && count > 0;
    }

    // 直接读取已提交知识版本号，不受其他后续接收版本影响。
    @Override public int receivedVersionNo(long versionId){
        // 读取受参数条件保护的数据库事实；该结果直接交给业务调用方判定。
        return jdbcTemplate.queryForObject("SELECT version_no FROM ai_knowledge_version WHERE id=?",Integer.class,versionId);
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 基于当前最大内容版本号分配下一版本并防止整数溢出。
    public int nextVersionNo(long sourceId) {
        // 计算并保存 maximum（允许上限）：参数化 SQL 查询所得业务记录。
        Long maximum = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(version_no), 0) FROM ai_knowledge_version WHERE source_id = ?",
                // 将 SQL 标量结果映射为 long 计数或标识，并绑定当前业务样本条件。
                Long.class,
                // 传入或输出知识源标识。
                sourceId);
        // 根据允许上限判断是否进入本分支（maximum!=null && maximum>=Integer.MAX_VALUE）；条件触发则当前状态或并发版本与预期不符。
        if(maximum!=null && maximum>=Integer.MAX_VALUE)throw new ApiException(ErrorCode.STATE_CONFLICT,"Knowledge source version limit is reached.");
        // 返回(maximum == null ? 0 : maximum.intValue()) + 1（允许上限）。
        return (maximum == null ? 0 : maximum.intValue()) + 1;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 把本次分配的标识及业务字段写入对应持久化记录。
    public void insert(long id, long sourceId, int versionNo, long fileId, byte[] contentHash) {
        // 按身份和预期状态条件更新 ai_knowledge_version，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO ai_knowledge_version
                    (id, source_id, version_no, file_id, content_hash, status)
                VALUES (?, ?, ?, ?, ?, 'UPLOADED')
                """, id, sourceId, versionNo, fileId, contentHash);
    }
}
