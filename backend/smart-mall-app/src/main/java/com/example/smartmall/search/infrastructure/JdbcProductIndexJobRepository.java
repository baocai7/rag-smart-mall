// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入IdWorker，生成持久化任务或审计主键。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入ProductIndexJobPage，用于管理端增量索引任务的分页数据与总数。
import com.example.smartmall.search.domain.ProductIndexJobPage;
// 引入ProductIndexJobQuery，用于管理端增量索引任务的商品、任务类型、状态、阶段及分页过滤条件。
import com.example.smartmall.search.domain.ProductIndexJobQuery;
// 引入ProductIndexJobRepository，用于增量索引任务的权限检查、分页/详情、重试状态、队列重排与审计存储端口。
import com.example.smartmall.search.domain.ProductIndexJobRepository;
// 引入ProductIndexJobRetryState，用于判断能否人工重试所需的任务状态、已重试次数、上限及outbox状态。
import com.example.smartmall.search.domain.ProductIndexJobRetryState;
// 引入ProductIndexJobSummary，用于管理端展示的增量索引任务摘要，包含关联商品和事件、阶段进度、重试、目标版本与时间。
import com.example.smartmall.search.domain.ProductIndexJobSummary;
// 引入Timestamp，按JDBC类型读取/绑定SQL数据。
import java.sql.Timestamp;
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入可追加列表，逐项组装候选、批次或条件。
import java.util.ArrayList;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入非空检查和可空值一致性比较工具。
import java.util.Objects;
// 引入JdbcTemplate，通过参数化JDBC访问数据库。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入Repository，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Repository;

// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 实现增量任务查询及人工重试，锁定任务关联事件后同时迁移两者状态，避免只重排一侧。
public class JdbcProductIndexJobRepository implements ProductIndexJobRepository {

    // 统一限定商品增量任务并关联outbox事件的SQL片段，供列表与详情复用。
    private static final String PRODUCT_GUARD = """
            FROM ops_index_job j
            LEFT JOIN ops_outbox_event e ON e.id = j.outbox_event_id
            WHERE j.job_type IN ('PRODUCT_UPSERT', 'PRODUCT_DELETE')
            """;

    // 保存参数化SQL执行器，由当前对象后续步骤读取。
    private final JdbcTemplate jdbc;

    // 注入JdbcProductIndexJobRepository所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public JdbcProductIndexJobRepository(JdbcTemplate jdbc) {
        // 保存参数化SQL执行器，供该对象后续业务步骤使用。
        this.jdbc = jdbc;
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 从SQL核验用户、角色及所需权限当前都有效。
    public boolean mayManage(long actor) {
        // 返回本步骤结果：从SQL核验用户、角色及所需权限当前都有效。
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL
                    AND r.role_code IN ('PRODUCT_OPERATOR','PLATFORM_ADMIN'))
                AND (SELECT COUNT(DISTINCT p.permission_code) FROM sys_user_role ur
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id
                  WHERE ur.user_id=? AND p.permission_code IN ('catalog:manage','index-job:manage'))=2
                """,Boolean.class,actor,actor));
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 写入人工重试审计，只记录任务标识、重试次数和下次执行时间。
    public void auditRetry(long actor,String trace,long jobId,int retryCount,LocalDateTime nextRetryAt) {
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        jdbc.update("""
                INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,after_json)
                VALUES (?,?,?,(SELECT r.role_code FROM sys_user_role ur JOIN sys_role r ON r.id=ur.role_id
                  WHERE ur.user_id=? AND r.status='ACTIVE' AND r.role_code IN ('PLATFORM_ADMIN','PRODUCT_OPERATOR')
                  ORDER BY CASE r.role_code WHEN 'PLATFORM_ADMIN' THEN 0 ELSE 1 END LIMIT 1),
                  'PRODUCT_INDEX_JOB_RETRY_REQUESTED','PRODUCT_INDEX_JOB',?,'SUCCESS',
                  JSON_OBJECT('status','RETRY_WAIT','retryCount',?,'nextRetryAt',?))
                """,IdWorker.getId(),trace,actor,actor,Long.toString(jobId),retryCount,nextRetryAt.toString());
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 应用已验证筛选条件查询总数与当前页，并返回管理端分页模型。
    public ProductIndexJobPage findPage(ProductIndexJobQuery query) {
        // 创建可追加的必须同时满足的过滤条件，按本步骤处理顺序收集数据。
        List<Object> filters = new ArrayList<>();
        // 将PRODUCT_GUARD作为SQL筛选片段。
        String where = PRODUCT_GUARD;
        // 已提供商品标识时才执行该可选分支，不把缺省值当作有效条件。
        if (query.productId() != null) {
            // 计算并保存SQL筛选片段，供当前步骤的后续校验或结果组装使用。
            where += " AND j.product_id = ?";
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            filters.add(query.productId());
        }
        // 已提供索引任务类型时才执行该可选分支，不把缺省值当作有效条件。
        if (query.jobType() != null) {
            // 计算并保存SQL筛选片段，供当前步骤的后续校验或结果组装使用。
            where += " AND j.job_type = ?";
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            filters.add(query.jobType());
        }
        // 已提供当前状态时才执行该可选分支，不把缺省值当作有效条件。
        if (query.status() != null) {
            // 计算并保存SQL筛选片段，供当前步骤的后续校验或结果组装使用。
            where += " AND j.status = ?";
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            filters.add(query.status());
        }
        // 已提供索引任务处理阶段时才执行该可选分支，不把缺省值当作有效条件。
        if (query.stage() != null) {
            // 计算并保存SQL筛选片段，供当前步骤的后续校验或结果组装使用。
            where += " AND j.stage = ?";
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            filters.add(query.stage());
        }

        // 在数据库内聚合满足筛选条件的计数或时间，避免把全量记录读入应用。
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + where,
                filters.toArray(), Long.class);
        // 创建可追加的按占位符顺序排列的SQL参数，按本步骤处理顺序收集数据。
        List<Object> arguments = new ArrayList<>(filters);
        // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
        arguments.add(query.size());
        // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
        arguments.add((long) (query.page() - 1) * query.size());
        // 构建任务分页固定投影SQL，后续拼接服务端白名单筛选片段和固定排序，条件值使用绑定参数。
        String sql = """
                SELECT j.id, j.job_no, j.job_type, j.product_id, j.outbox_event_id,
                       j.stage, j.status, j.progress_percent, j.retry_count, j.max_retry,
                       j.target_version, j.error_code, j.error_message, j.started_at, j.finished_at,
                       j.created_at, j.updated_at
                """ + where + " ORDER BY j.created_at DESC, j.id DESC LIMIT ? OFFSET ?";
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        List<ProductIndexJobSummary> items = jdbc.query(sql, arguments.toArray(),
                (resultSet, rowNumber) -> mapSummary(resultSet));
        // 返回管理端增量索引任务的分页数据与总数对象。
        return new ProductIndexJobPage(items, total == null ? 0 : total, query.page(), query.size());
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 按任务ID读取单个增量索引任务详情。
    public ProductIndexJobSummary findDetail(long jobId) {
        // 返回本步骤结果：按任务ID读取单个增量索引任务详情。
        return jdbc.query("""
                SELECT j.id, j.job_no, j.job_type, j.product_id, j.outbox_event_id,
                       j.stage, j.status, j.progress_percent, j.retry_count, j.max_retry,
                       j.target_version, j.error_code, j.error_message, j.started_at, j.finished_at,
                       j.created_at, j.updated_at
                """ + PRODUCT_GUARD + " AND j.id = ?", resultSet ->
                resultSet.next() ? mapSummary(resultSet) : null, jobId);
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 读取任务与关联事件的状态和重试计数，供重试策略判定。
    public ProductIndexJobRetryState findRetryState(long jobId) {
        // 返回本步骤结果：读取任务与关联事件的状态和重试计数，供重试策略判定。
        return jdbc.query("""
                SELECT j.status, j.retry_count, j.max_retry, e.status AS outbox_status
                """ + PRODUCT_GUARD + " AND j.id = ?", resultSet -> resultSet.next()
                ? new ProductIndexJobRetryState(
                        // 从SQL结果行读取status，按领域字段类型还原当前记录。
                        resultSet.getString("status"),
                        // 从SQL结果行读取retry_count，按领域字段类型还原当前记录。
                        resultSet.getInt("retry_count"),
                        // 从SQL结果行读取max_retry，按领域字段类型还原当前记录。
                        resultSet.getInt("max_retry"),
                        // 从SQL结果行读取outbox_status，按领域字段类型还原当前记录。
                        resultSet.getString("outbox_status"))
                : null, jobId);
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 锁定任务及关联事件，校验双方业务标识与版本一致，再以条件更新同时重新排队。
    public boolean scheduleRetry(long jobId, int expectedRetryCount, LocalDateTime nextRetryAt) {
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        List<RetryTarget> targets = jdbc.query("""
                SELECT j.outbox_event_id, j.job_type, j.product_id, j.target_version,
                       e.aggregate_type, e.aggregate_id, e.aggregate_version,
                       e.status AS outbox_status, e.event_type,
                       e.retry_count AS outbox_retry_count
                  FROM ops_index_job j
                  LEFT JOIN ops_outbox_event e ON e.id = j.outbox_event_id
                 WHERE j.id = ?
                 FOR UPDATE
                """, (resultSet, rowNumber) -> new RetryTarget(
                // 从SQL结果行读取outbox_event_id，按领域字段类型还原当前记录。
                resultSet.getObject("outbox_event_id", Long.class),
                // 从SQL结果行读取job_type，按领域字段类型还原当前记录。
                resultSet.getString("job_type"),
                // 从SQL结果行读取product_id，按领域字段类型还原当前记录。
                resultSet.getObject("product_id", Long.class),
                // 从SQL结果行读取target_version，按领域字段类型还原当前记录。
                resultSet.getObject("target_version", Long.class),
                // 从SQL结果行读取aggregate_type，按领域字段类型还原当前记录。
                resultSet.getString("aggregate_type"),
                // 从SQL结果行读取aggregate_id，按领域字段类型还原当前记录。
                resultSet.getObject("aggregate_id", Long.class),
                // 从SQL结果行读取aggregate_version，按领域字段类型还原当前记录。
                resultSet.getObject("aggregate_version", Long.class),
                // 从SQL结果行读取outbox_status，按领域字段类型还原当前记录。
                resultSet.getString("outbox_status"),
                // 从SQL结果行读取event_type，按领域字段类型还原当前记录。
                resultSet.getString("event_type"),
                // 从SQL结果行读取outbox_retry_count，按领域字段类型还原当前记录。
                resultSet.getInt("outbox_retry_count")), jobId);
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if (targets.isEmpty()) {
            // 返回否定结果。
            return false;
        }
        // 取得已确认非空批次中的首个target，沿用查询或召回返回顺序。
        RetryTarget target = targets.getFirst();
        // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
        if (target.outboxEventId() == null
                || !"PRODUCT".equals(target.outboxAggregateType())
                || !"DEAD".equals(target.outboxStatus())
                || !Objects.equals(target.eventType(), target.jobType())
                || !Objects.equals(target.productId(), target.aggregateId())
                || !Objects.equals(target.targetVersion(), target.aggregateVersion())
                || target.outboxRetryCount() != expectedRetryCount) {
            // 返回否定结果。
            return false;
        }
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        int updatedJob = jdbc.update("""
                UPDATE ops_index_job
                   SET status = 'RETRY_WAIT',
                       retry_count = retry_count + 1,
                       next_retry_at = ?,
                       error_code = NULL,
                       error_message = NULL,
                       finished_at = NULL,
                       lease_owner = NULL,
                       lease_until = NULL,
                       heartbeat_at = NULL,
                       updated_at = CURRENT_TIMESTAMP(3)
                 WHERE id = ?
                   AND job_type IN ('PRODUCT_UPSERT', 'PRODUCT_DELETE')
                   AND status = 'FAILED'
                   AND retry_count = ?
                   AND retry_count < max_retry
                """, nextRetryAt, jobId, expectedRetryCount);
        // 任务条件更新未精确命中1行说明并发状态或重试预算已变化，不再重排关联事件。
        if (updatedJob != 1) {
            // 返回否定结果。
            return false;
        }

        // Keep the job and its outbox event in the same transaction. If this
        // second CAS misses, the service transaction rolls back the job update.
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        int updatedOutbox = jdbc.update("""
                UPDATE ops_outbox_event
                   SET status = 'RETRY_WAIT',
                       retry_count = retry_count + 1,
                       next_attempt_at = ?,
                       processed_at = NULL,
                       last_error = NULL,
                       lease_owner = NULL,
                       lease_token = NULL,
                       lease_until = NULL,
                       heartbeat_at = NULL,
                       updated_at = CURRENT_TIMESTAMP(3)
                 WHERE id = ?
                   AND aggregate_type = 'PRODUCT'
                   AND status = 'DEAD'
                   AND retry_count = ?
                """, nextRetryAt, target.outboxEventId(), expectedRetryCount);
        // 返回本步骤结果：锁定任务及关联事件，校验双方业务标识与版本一致，再以条件更新同时重新排队。
        return updatedOutbox == 1;
    }

    // 把SQL结果行映射成索引任务摘要，正确保留可空外键和时间。
    private static ProductIndexJobSummary mapSummary(java.sql.ResultSet resultSet)
            throws java.sql.SQLException {
        // 计算并保存商品标识，供当前步骤的后续校验或结果组装使用。
        long productId = resultSet.getLong("product_id");
        // 计算并保存关联商品事件标识，供当前步骤的后续校验或结果组装使用。
        long outboxEventId = resultSet.getLong("outbox_event_id");
        // 立即读取JDBC wasNull标记，区分SQL NULL与getLong返回的0，保留可空外键或版本。
        boolean outboxEventIdWasNull = resultSet.wasNull();
        // 计算并保存事件目标业务版本，供当前步骤的后续校验或结果组装使用。
        long targetVersion = resultSet.getLong("target_version");
        // 立即读取JDBC wasNull标记，区分SQL NULL与getLong返回的0，保留可空外键或版本。
        boolean targetVersionWasNull = resultSet.wasNull();
        // 返回管理端展示的增量索引任务摘要对象。
        return new ProductIndexJobSummary(
                // 从SQL结果行读取id，按领域字段类型还原当前记录。
                resultSet.getLong("id"),
                // 从SQL结果行读取job_no，按领域字段类型还原当前记录。
                resultSet.getString("job_no"),
                // 从SQL结果行读取job_type，按领域字段类型还原当前记录。
                resultSet.getString("job_type"),
                productId,
                outboxEventIdWasNull ? null : outboxEventId,
                // 从SQL结果行读取stage，按领域字段类型还原当前记录。
                resultSet.getString("stage"),
                // 从SQL结果行读取status，按领域字段类型还原当前记录。
                resultSet.getString("status"),
                // 从SQL结果行读取progress_percent，按领域字段类型还原当前记录。
                resultSet.getInt("progress_percent"),
                // 从SQL结果行读取retry_count，按领域字段类型还原当前记录。
                resultSet.getInt("retry_count"),
                // 从SQL结果行读取max_retry，按领域字段类型还原当前记录。
                resultSet.getInt("max_retry"),
                targetVersionWasNull ? null : targetVersion,
                // 从SQL结果行读取error_code，按领域字段类型还原当前记录。
                resultSet.getString("error_code"),
                // 从SQL结果行读取error_message，按领域字段类型还原当前记录。
                resultSet.getString("error_message"),
                // 从SQL结果行读取started_at，按领域字段类型还原当前记录。
                toLocalDateTime(resultSet.getTimestamp("started_at")),
                // 从SQL结果行读取finished_at，按领域字段类型还原当前记录。
                toLocalDateTime(resultSet.getTimestamp("finished_at")),
                // 从SQL结果行读取created_at，按领域字段类型还原当前记录。
                toLocalDateTime(resultSet.getTimestamp("created_at")),
                // 从SQL结果行读取updated_at，按领域字段类型还原当前记录。
                toLocalDateTime(resultSet.getTimestamp("updated_at")));
    }

    // 把可空JDBC时间戳转换成本地日期时间类型。
    private static LocalDateTime toLocalDateTime(Timestamp value) {
        // 返回本步骤结果：把可空JDBC时间戳转换成本地日期时间类型。
        return value == null ? null : value.toLocalDateTime();
    }

    // 任务与关联事件的锁定快照，人工重试前据此校验双方一致性。
    private record RetryTarget(Long outboxEventId, String jobType, Long productId,
            // 声明或传递targetVersion（事件目标业务版本），保持调用参数与当前业务范围一致。
            Long targetVersion, String outboxAggregateType, Long aggregateId,
            // 声明或传递aggregateVersion（事件产生时商品版本）、outboxStatus（关联事件状态）、eventType（商品变更事件类型），保持调用参数与当前业务范围一致。
            Long aggregateVersion, String outboxStatus, String eventType,
            // 保留事件自己的重试计数；人工重试前必须与任务预期重试计数一致。
            int outboxRetryCount) {
    }
}
