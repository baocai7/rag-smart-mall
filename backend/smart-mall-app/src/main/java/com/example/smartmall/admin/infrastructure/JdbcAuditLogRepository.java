// 声明审计日志所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.infrastructure;

// 引入 IdWorker：生成分布式业务主键或使用持久化工具。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 AuditLogEntry：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditLogEntry;
// 引入 AuditLogQuery：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditLogQuery;
// 引入 AuditLogRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditLogRepository;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 JsonProcessingException：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.core.JsonProcessingException;
// 引入 ObjectMapper：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 Timestamp：读取 JDBC 数据列和数据库时间。
import java.sql.Timestamp;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 ArrayList：使用集合、可选值、编码及文本工具。
import java.util.ArrayList;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 MapSqlParameterSource：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
// 引入 NamedParameterJdbcTemplate：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
// 引入 Repository：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Repository;
// 引入 Transactional：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Transactional;

// 注册持久化适配器，并使用 Spring 的数据访问异常体系。
@Repository
// 审计日志：实现数据库、缓存或密码学等基础设施适配。
public class JdbcAuditLogRepository implements AuditLogRepository {
    // 声明JDBC 数据库访问器依赖，由构造器注入后供业务使用。
    private final NamedParameterJdbcTemplate jdbc;
    // 声明JSON 编解码器依赖，由构造器注入后供业务使用。
    private final ObjectMapper mapper;
    // 声明审计 JSON 脱敏组件依赖，由构造器注入后供业务使用。
    private final AuditLogRedactor redactor;

    // 通过构造器接收审计日志所需依赖，并保存供后续业务调用。
    public JdbcAuditLogRepository(NamedParameterJdbcTemplate jdbc, ObjectMapper mapper) {
        // 保存JDBC 数据库访问器依赖或配置，供实例方法复用。
        this.jdbc = jdbc;
        // 保存JSON 编解码器依赖或配置，供实例方法复用。
        this.mapper = mapper;
        // 保存审计 JSON 脱敏组件依赖或配置，供实例方法复用。
        this.redactor = new AuditLogRedactor(mapper);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 核实当前数据库授权是否允许读取。
    public boolean mayRead(long actor) {
        // 查询用户、用户角色关联、角色、角色权限关联、权限；以有效用户、角色和权限关系作为实时授权依据。
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                    JOIN sys_user_role ur ON ur.user_id=u.id
                    JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=r.id
                    JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='audit:read'
                    WHERE u.id=:actor AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, new MapSqlParameterSource("actor", actor), Boolean.class));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 核实当前数据库授权是否允许审批或下载审计导出。
    public boolean mayExport(long actor) {
        // 查询用户、用户角色关联、角色、角色权限关联、权限；以有效用户、角色和权限关系作为实时授权依据。
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                    JOIN sys_user_role ur ON ur.user_id=u.id
                    JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=r.id
                    JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='audit:export'
                    WHERE u.id=:actor AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, new MapSqlParameterSource("actor", actor), Boolean.class));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // find。
    public List<AuditLogEntry> find(AuditLogQuery q) {
        // 取得动态 SQL 或文本缓冲区，保存为动态 WHERE 条件供后续使用。
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        // 取得MapSqlParameterSource对象，保存为SQL 命名参数集合供后续使用。
        MapSqlParameterSource p = new MapSqlParameterSource();
        // 有筛选值时添加等值条件与命名绑定值。
        equal(where,p,"actor_user_id",q.actorUserId(),"actor");
        // 有筛选值时添加等值条件与命名绑定值。
        equal(where,p,"action_code",q.actionCode(),"action");
        // 有筛选值时添加等值条件与命名绑定值。
        equal(where,p,"target_type",q.targetType(),"targetType");
        // 有筛选值时添加等值条件与命名绑定值。
        equal(where,p,"target_id",q.targetId(),"targetId");
        // 有筛选值时添加等值条件与命名绑定值。
        equal(where,p,"result_code",q.resultCode(),"result");
        // 有筛选值时添加等值条件与命名绑定值。
        equal(where,p,"trace_id",q.traceId(),"trace");
        // 若当前数据与业务边界比较所得的判定，进入此分支处理。
        if(q.from()!=null){where.append(" AND created_at >= :from");p.addValue("from",q.from());}
        // 若当前数据与业务边界比较所得的判定，进入此分支处理。
        if(q.to()!=null){where.append(" AND created_at <= :to");p.addValue("to",q.to());}
        // 若当前数据与业务边界比较所得的判定，进入此分支处理。
        if(q.cursorCreatedAt()!=null){where.append(" AND (created_at < :cursorAt OR (created_at = :cursorAt AND id < :cursorId))");p.addValue("cursorAt",q.cursorCreatedAt()).addValue("cursorId",q.cursorId());}
        // 传入SQL 命名参数集合经 addValue 处理得到的业务值，对应上方调用或结果构造中的参数。
        p.addValue("limit",q.limit());
        // 返回AuditLogEntry对象。
        return jdbc.query("SELECT id, trace_id, actor_user_id, actor_role_code, action_code, target_type, target_id, result_code, before_json, after_json, created_at FROM sys_audit_log"+where+" ORDER BY created_at DESC, id DESC LIMIT :limit",p,(rs,n)->new AuditLogEntry(
                // 传入数据库列 id 的值、数据库列 trace_id 的值、数据库列 actor_user_id 的值，按上方方法或记录构造器的参数顺序绑定。
                rs.getLong("id"),rs.getString("trace_id"),rs.getObject("actor_user_id",Long.class),
                // 传入数据库列 actor_role_code 的值、数据库列 action_code 的值、数据库列 target_type 的值，按上方方法或记录构造器的参数顺序绑定。
                rs.getString("actor_role_code"),rs.getString("action_code"),rs.getString("target_type"),
                // 传入数据库列 target_id 的值、数据库列 result_code 的值、数据库列 before_json 的值，按上方方法或记录构造器的参数顺序绑定。
                rs.getString("target_id"),rs.getString("result_code"),redactor.redact(rs.getString("before_json")),
                // 传入数据库列 after_json 的值、查询结果中的数据库时间戳，按上方方法或记录构造器的参数顺序绑定。
                redactor.redact(rs.getString("after_json")),rs.getTimestamp("created_at").toLocalDateTime()));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 写入导出申请及其范围和确认凭据。
    public void appendExportRequest(long jobId,long actorUserId,String actorRoleCode,String traceId,
            // 接收已审批的导出范围 JSON、申请确认语绑定摘要，供本方法或记录组件使用。
            String scopeJson,String confirmationHash) {
        // 向ops_maintenance_job写入记录。
        jdbc.update("INSERT INTO ops_maintenance_job (id,job_no,job_type,scope_json,status,progress_percent,requested_by,confirmation_hash) VALUES (:id,:jobNo,'AUDIT_EXPORT',:scope,'PENDING',0,:actor,UNHEX(:confirmationHash))",
                    // 传入MapSqlParameterSource对象，对应上方调用或结果构造中的参数。
                    new MapSqlParameterSource().addValue("id",jobId)
                            // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                            .addValue("jobNo","AUD-EXP-"+Long.toUnsignedString(jobId))
                            // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                            .addValue("scope",scopeJson).addValue("actor",actorUserId)
                            // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                            .addValue("confirmationHash",confirmationHash));
        // 向审计日志写入记录。
        jdbc.update("INSERT INTO sys_audit_log (id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,before_json,after_json) VALUES (:auditId,:trace,:actor,:role,'AUDIT_EXPORT_REQUESTED','AUDIT_EXPORT',:target,'SUCCESS',NULL,:scope)",
                    // 传入MyBatis-Plus 生成的唯一主键，对应上方调用或结果构造中的参数。
                    new MapSqlParameterSource().addValue("auditId",IdWorker.getId()).addValue("trace",traceId)
                            // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                            .addValue("actor",actorUserId).addValue("role",actorRoleCode)
                            // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                            .addValue("target",Long.toUnsignedString(jobId)).addValue("scope",scopeJson));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 按申请 ID 查询导出审批与执行状态。
    public com.example.smartmall.admin.domain.AuditExportRequest findExportRequest(long jobId) {
        // 返回JDBC 数据库访问器经 query 处理得到的业务值。
        return jdbc.query("SELECT id,job_no,status,progress_percent,requested_by,result_file_id,created_at,finished_at FROM ops_maintenance_job WHERE id=:id AND job_type='AUDIT_EXPORT'",
                // 传入MapSqlParameterSource对象，对应上方调用或结果构造中的参数。
                new MapSqlParameterSource("id",jobId),rs->rs.next()?new com.example.smartmall.admin.domain.AuditExportRequest(
                        // 传入数据库列 id 的值、数据库列 job_no 的值、数据库列 status 的值、数据库列 progress_percent 的值，按上方方法或记录构造器的参数顺序绑定。
                        rs.getLong("id"),rs.getString("job_no"),rs.getString("status"),rs.getInt("progress_percent"),
                        // 传入数据库列 requested_by 的值、数据库列 result_file_id 的值，按上方方法或记录构造器的参数顺序绑定。
                        rs.getObject("requested_by",Long.class),rs.getObject("result_file_id",Long.class),
                        // 传入查询结果中的数据库时间戳，对应上方调用或结果构造中的参数。
                        rs.getTimestamp("created_at").toLocalDateTime(),
                        // 传入查询结果中的数据库时间戳，对应上方调用或结果构造中的参数。
                        rs.getTimestamp("finished_at")==null?null:rs.getTimestamp("finished_at").toLocalDateTime()):null);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 禁止申请人自审，并以条件更新写入审批决定和审计记录。
    public boolean decideExport(long jobId, long requesterId, long reviewerId, boolean approve,
            // 接收申请或审批原因、请求链路标识，供本方法或记录组件使用。
            String reason, String traceId) {
        // 取得根据是否审核通过选择约定的文本或状态常量或约定的文本或状态常量，保存为待迁移的新状态供后续使用。
        String nextStatus = approve ? "APPROVED" : "REJECTED";
        // 按条件更新ops_maintenance_job。
        int changed = jdbc.update("""
                UPDATE ops_maintenance_job
                SET status=:status, approved_by=:reviewer, approved_at=CURRENT_TIMESTAMP(3),
                    rejection_reason=:reason, updated_at=CURRENT_TIMESTAMP(3)
                WHERE id=:id AND job_type='AUDIT_EXPORT' AND status='PENDING' AND requested_by<>:reviewer
                """, new MapSqlParameterSource().addValue("status", nextStatus)
                // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                .addValue("reviewer", reviewerId).addValue("reason", approve ? null : reason)
                // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                .addValue("id", jobId));
        // 若当前数据与业务边界比较所得的判定，立即返回或拒绝继续处理。
        if (changed != 1) return false;
        // 向审计日志写入记录。
        jdbc.update("""
                INSERT INTO sys_audit_log
                  (id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,
                   result_code,before_json,after_json)
                VALUES (:auditId,:trace,:reviewer,:role,:action,'AUDIT_EXPORT',
                        :target,'SUCCESS',:beforeJson,:afterJson)
                """, new MapSqlParameterSource().addValue("auditId", IdWorker.getId())
                // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                .addValue("trace", traceId).addValue("reviewer", reviewerId)
                // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                .addValue("role", "PLATFORM_ADMIN")
                // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                .addValue("action", approve ? "AUDIT_EXPORT_APPROVED" : "AUDIT_EXPORT_REJECTED")
                // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                .addValue("target", Long.toUnsignedString(jobId))
                // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                .addValue("beforeJson", "{\"status\":\"PENDING\",\"requestedBy\":\""
                        // 续接业务编号、审计 JSON 或知识正文中的固定分隔符和已有值。
                        + Long.toUnsignedString(requesterId) + "\"}")
                // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                .addValue("afterJson", "{\"status\":\"" + nextStatus + "\",\"reason\":\""
                        // 续接业务编号、审计 JSON 或知识正文中的固定分隔符和已有值。
                        + jsonString(reason) + "\"}"));
        // 返回当前格式、状态、成员或数量检查的布尔判定。
        return true;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 原子领取一条已批准且可执行的导出任务。
    public AuditExportJob claimApprovedExport(String workerId) {
        // 按条件更新ops_maintenance_job；按上限截取结果。
        int changed = jdbc.update("""
                UPDATE ops_maintenance_job
                   SET status='RUNNING', worker_token=:worker, started_at=CURRENT_TIMESTAMP(3),
                       updated_at=CURRENT_TIMESTAMP(3)
                 WHERE job_type='AUDIT_EXPORT' AND status='APPROVED'
                 ORDER BY created_at, id LIMIT 1
                """, new MapSqlParameterSource().addValue("worker", workerId));
        // 若当前数据与业务边界比较所得的判定，立即返回或拒绝继续处理。
        if (changed != 1) return null;
        // 查询ops_maintenance_job。
        return jdbc.query("""
                SELECT id, scope_json, requested_by FROM ops_maintenance_job
                 WHERE job_type='AUDIT_EXPORT' AND status='RUNNING' AND worker_token=:worker
                """, new MapSqlParameterSource("worker", workerId), rs -> rs.next()
                // 条件成立时采用AuditExportJob对象。
                ? new AuditExportJob(rs.getLong("id"), rs.getString("scope_json"), rs.getLong("requested_by"))
                // 条件不成立时采用空值。
                : null);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 按已审批的筛选范围读取待导出审计日志。
    public List<AuditLogEntry> findForExport(AuditLogQuery q) {
        // 返回当前表达式确定的业务值。
        return find(q);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 把运行中的导出任务关联文件并标记完成。
    public boolean completeExport(long jobId, long fileId, LocalDateTime expiresAt) {
        // 按条件更新ops_maintenance_job。
        return jdbc.update("""
                UPDATE ops_maintenance_job
                   SET status='SUCCEEDED', progress_percent=100, result_file_id=:fileId,
                       result_expires_at=:expiresAt, finished_at=CURRENT_TIMESTAMP(3),
                       error_message=NULL, updated_at=CURRENT_TIMESTAMP(3)
                 WHERE id=:id AND job_type='AUDIT_EXPORT' AND status='RUNNING'
                """, new MapSqlParameterSource().addValue("id", jobId)
                // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                .addValue("fileId", fileId).addValue("expiresAt", expiresAt)) == 1;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 将导出任务标记失败并记录允许的错误码。
    public boolean failExport(long jobId, String errorCode) {
        // 按条件更新ops_maintenance_job。
        return jdbc.update("""
                UPDATE ops_maintenance_job
                   SET status='FAILED', error_message=:error, finished_at=CURRENT_TIMESTAMP(3),
                       updated_at=CURRENT_TIMESTAMP(3)
                 WHERE id=:id AND job_type='AUDIT_EXPORT' AND status='RUNNING'
                """, new MapSqlParameterSource().addValue("id", jobId)
                // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                .addValue("error", errorCode)) == 1;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 批量查询需要清理的过期导出记录。
    public List<ExpiredAuditExport> findExpiredExports(int limit) {
        // 查询ops_maintenance_job、sys_file_object；按上限截取结果。
        return jdbc.query("""
                SELECT j.id, j.result_file_id, f.bucket, f.object_key
                  FROM ops_maintenance_job j LEFT JOIN sys_file_object f ON f.id=j.result_file_id
                 WHERE j.job_type='AUDIT_EXPORT' AND j.status='SUCCEEDED'
                   AND j.result_expires_at IS NOT NULL AND j.result_expires_at <= CURRENT_TIMESTAMP(3)
                 ORDER BY j.result_expires_at, j.id LIMIT :limit
                """, new MapSqlParameterSource("limit", limit), (rs, n) ->
                // 传入ExpiredAuditExport对象，对应上方调用或结果构造中的参数。
                new ExpiredAuditExport(rs.getLong("id"), rs.getObject("result_file_id", Long.class),
                        // 传入数据库列 bucket 的值、数据库列 object_key 的值，按上方方法或记录构造器的参数顺序绑定。
                        rs.getString("bucket"), rs.getString("object_key")));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 条件更新导出记录为已过期。
    public boolean markExpired(long jobId) {
        // 按条件更新ops_maintenance_job。
        return jdbc.update("""
                UPDATE ops_maintenance_job SET status='EXPIRED', updated_at=CURRENT_TIMESTAMP(3)
                 WHERE id=:id AND job_type='AUDIT_EXPORT' AND status='SUCCEEDED'
                   AND result_expires_at <= CURRENT_TIMESTAMP(3)
                """, new MapSqlParameterSource("id", jobId)) == 1;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 读取尚未下载且未过期的导出文件信息。
    public AuditExportDownload findExportDownload(long jobId) {
        // 查询ops_maintenance_job、sys_file_object。
        return jdbc.query("""
                SELECT j.id, f.object_key, f.content_type, f.original_name, f.size_bytes
                  FROM ops_maintenance_job j JOIN sys_file_object f ON f.id=j.result_file_id
                 WHERE j.id=:id AND j.job_type='AUDIT_EXPORT' AND j.status='SUCCEEDED'
                   AND j.downloaded_at IS NULL AND j.result_expires_at > CURRENT_TIMESTAMP(3)
                   AND f.status='ACTIVE' AND f.deleted_at IS NULL
                """, new MapSqlParameterSource("id", jobId), rs -> rs.next()
                // 条件成立时采用AuditExportDownload对象。
                ? new AuditExportDownload(rs.getLong("id"), rs.getString("object_key"),
                        // 传入数据库列 content_type 的值、数据库列 original_name 的值、数据库列 size_bytes 的值，按上方方法或记录构造器的参数顺序绑定。
                        rs.getString("content_type"), rs.getString("original_name"), rs.getLong("size_bytes"))
                // 条件不成立时采用空值。
                : null);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 声明事务边界。
    @Transactional
    // 原子消耗一次性下载资格并追加审计记录。
    public boolean markDownloaded(long jobId, long actorId, String traceId) {
        // 按条件更新ops_maintenance_job。
        int changed = jdbc.update("""
                UPDATE ops_maintenance_job SET downloaded_at=CURRENT_TIMESTAMP(3), updated_at=CURRENT_TIMESTAMP(3)
                 WHERE id=:id AND job_type='AUDIT_EXPORT' AND status='SUCCEEDED'
                   AND downloaded_at IS NULL AND result_expires_at > CURRENT_TIMESTAMP(3)
                """, new MapSqlParameterSource("id", jobId));
        // 若当前数据与业务边界比较所得的判定，立即返回或拒绝继续处理。
        if (changed != 1) return false;
        // 向审计日志写入记录。
        jdbc.update("""
                INSERT INTO sys_audit_log
                  (id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,after_json)
                VALUES (:id,:trace,:actor,'PLATFORM_ADMIN','AUDIT_EXPORT_DOWNLOADED','AUDIT_EXPORT',:target,'SUCCESS',
                        '{\"status\":\"DOWNLOADED\"}')
                """, new MapSqlParameterSource().addValue("id", IdWorker.getId())
                // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                .addValue("trace", traceId).addValue("actor", actorId)
                // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                .addValue("target", Long.toUnsignedString(jobId)));
        // 返回当前格式、状态、成员或数量检查的布尔判定。
        return true;
    }

    // 把文本转义为可安全写入审计 JSON 字符串的内容。
    private String jsonString(String value) {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得writeValueAsString的结果，保存为编码后的数据供后续使用。
            String encoded = mapper.writeValueAsString(value);
            // 返回集合或文本的实际长度。
            return encoded.substring(1, encoded.length() - 1);
        }
        // 处理文件读写或 JSON 编解码失败，按本分支约定报错或保留清理进度。
        catch (JsonProcessingException ex) { throw new IllegalStateException("Could not encode audit reason.", ex); }
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 把运行时间超过配置上限的任务标记失败。
    public int failStaleExports(int maxRunningAgeSeconds, int limit) {
        // 按条件更新ops_maintenance_job；按上限截取结果。
        return jdbc.update("""
                UPDATE ops_maintenance_job
                   SET status='FAILED', error_message='EXPORT_WORKER_TIMEOUT',
                       finished_at=CURRENT_TIMESTAMP(3), updated_at=CURRENT_TIMESTAMP(3)
                 WHERE job_type='AUDIT_EXPORT' AND status='RUNNING'
                   AND COALESCE(started_at, created_at) < TIMESTAMPADD(SECOND, -:age, CURRENT_TIMESTAMP(3))
                 ORDER BY created_at, id LIMIT :limit
                """, new MapSqlParameterSource().addValue("age", maxRunningAgeSeconds).addValue("limit", limit));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 查找当前桶中失败导出任务遗留的文件对象。
    public List<FailedExportArtifact> findFailedExportArtifacts(String bucket, int limit) {
        // 查询ops_maintenance_job、sys_file_object；按上限截取结果。
        return jdbc.query("""
                SELECT j.id AS job_id, f.id AS file_id, f.object_key
                  FROM ops_maintenance_job j JOIN sys_file_object f
                    ON f.object_key=CONCAT('audit-export/',j.id,'.csv')
                   AND f.created_by=j.requested_by
                 WHERE j.job_type='AUDIT_EXPORT' AND j.status='FAILED'
                   AND f.bucket=:bucket AND f.biz_type='EXPORT' AND f.deleted_at IS NULL
                   AND f.status IN ('UPLOADING','FAILED','ACTIVE')
                 ORDER BY f.created_at, f.id LIMIT :limit
                """, new MapSqlParameterSource().addValue("bucket", bucket).addValue("limit", limit),
                // 传入FailedExportArtifact对象，对应上方调用或结果构造中的参数。
                (rs, n) -> new FailedExportArtifact(rs.getLong("job_id"), rs.getLong("file_id"), rs.getString("object_key")));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 确认文件对象删除后标记元数据已清理。
    public boolean markFailedExportArtifactDeleted(long jobId, long fileId, String bucket) {
        // 按条件更新sys_file_object、ops_maintenance_job。
        return jdbc.update("""
                UPDATE sys_file_object f JOIN ops_maintenance_job j
                    ON f.object_key=CONCAT('audit-export/',j.id,'.csv') AND f.created_by=j.requested_by
                   SET f.status='DELETED', f.deleted_at=CURRENT_TIMESTAMP(3)
                 WHERE j.id=:job AND j.job_type='AUDIT_EXPORT' AND j.status='FAILED'
                   AND f.id=:file AND f.bucket=:bucket AND f.biz_type='EXPORT'
                   AND f.deleted_at IS NULL AND f.status IN ('UPLOADING','FAILED','ACTIVE')
                """, new MapSqlParameterSource().addValue("job", jobId).addValue("file", fileId).addValue("bucket", bucket)) == 1;
    }

    // 有筛选值时添加等值条件与命名绑定值。
    private void equal(StringBuilder where,MapSqlParameterSource p,String column,Object value,String parameter){
        // 若当前待校验值有值，进入此分支处理。
        if(value!=null){where.append(" AND ").append(column).append(" = :").append(parameter);p.addValue(parameter,value);}
    }
}
