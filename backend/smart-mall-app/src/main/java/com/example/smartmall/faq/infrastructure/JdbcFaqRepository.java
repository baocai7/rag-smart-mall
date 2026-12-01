// 声明FAQ 问答与审核流程所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.faq.infrastructure;

// 引入 IdWorker：生成分布式业务主键或使用持久化工具。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 *：FAQ 问答模块提供的类型或工具。
import com.example.smartmall.faq.domain.*;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 Timestamp：读取 JDBC 数据列和数据库时间。
import java.sql.Timestamp;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 ArrayList：使用集合、可选值、编码及文本工具。
import java.util.ArrayList;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 DuplicateKeyException：识别数据库访问失败与约束冲突。
import org.springframework.dao.DuplicateKeyException;
// 引入 JdbcTemplate：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Repository;
// 引入 Transactional：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Transactional;

// 注册持久化适配器，并使用 Spring 的数据访问异常体系。
@Repository
// FAQ 数据库适配：通过行锁、预期版本和状态条件约束草稿及审核流程；禁止作者自审，关联知识版本与索引任务并记录审计。
public class JdbcFaqRepository implements FaqRepository {

    // 查询FAQ 主记录、FAQ 问答版本；按上限截取结果。
    private static final String SUMMARY_SELECT = """
            SELECT f.id, f.faq_code, f.product_id, f.title, f.status, f.version,
                   av.version_no AS active_version_no,
                   lv.version_no AS latest_version_no, lv.status AS latest_version_status,
                   f.updated_at
            FROM ai_faq f
            LEFT JOIN ai_faq_version av ON av.faq_id = f.id AND av.status = 'ACTIVE'
            LEFT JOIN ai_faq_version lv ON lv.id = (
                SELECT x.id FROM ai_faq_version x WHERE x.faq_id = f.id
                ORDER BY x.version_no DESC, x.id DESC LIMIT 1)
            WHERE f.deleted_at IS NULL
            """;

    // 声明JDBC 数据库访问器依赖，由构造器注入后供业务使用。
    private final JdbcTemplate jdbc;

    // 通过构造器接收FAQ 问答与审核流程所需依赖，并保存供后续业务调用。
    public JdbcFaqRepository(JdbcTemplate jdbc) {
        // 保存JDBC 数据库访问器依赖或配置，供实例方法复用。
        this.jdbc = jdbc;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 按数据库中当前用户、角色及权限关系核实管理权限。
    public boolean mayManage(long actorId) {
        // 查询用户、用户角色关联、角色、角色权限关联、权限；以有效用户、角色和权限关系作为实时授权依据，动态值通过参数绑定传入。
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='faq:manage'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 按筛选条件查询总数和当前页数据。
    public FaqPage findPage(Long productId, String status, int page, int size) {
        // 取得动态 SQL 或文本缓冲区，保存为动态筛选 SQL供后续使用。
        StringBuilder filter = new StringBuilder();
        // 取得可逐步添加数据的列表，保存为SQL 绑定参数列表供后续使用。
        List<Object> args = new ArrayList<>();
        // 若productId有值，进入此分支处理。
        if (productId != null) {
            // 向动态筛选 SQL追加经过业务选择的 SQL 条件或文本片段。
            filter.append(" AND f.product_id = ?");
            // 向SQL 绑定参数列表追加本条数据或绑定参数。
            args.add(productId);
        }
        // 若状态编码有值，进入此分支处理。
        if (status != null) {
            // 向动态筛选 SQL追加经过业务选择的 SQL 条件或文本片段。
            filter.append(" AND f.status = ?");
            // 向SQL 绑定参数列表追加本条数据或绑定参数。
            args.add(status);
        }
        // 取得JDBC 数据库访问器经 queryForObject 处理得到的业务值，保存为匹配记录总数供后续使用。
        Long total = jdbc.queryForObject(
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "SELECT COUNT(*) FROM ai_faq f WHERE f.deleted_at IS NULL" + filter,
                // 传入当前表达式确定的业务值、SQL 绑定参数列表中的toArray，按上方方法或记录构造器的参数顺序绑定。
                Long.class, args.toArray());
        // 取得可逐步添加数据的列表，保存为包含分页参数的绑定列表供后续使用。
        List<Object> pageArgs = new ArrayList<>(args);
        // 向包含分页参数的绑定列表追加本条数据或绑定参数。
        pageArgs.add(size);
        // 向包含分页参数的绑定列表追加本条数据或绑定参数。
        pageArgs.add((long) (page - 1) * size);
        // 取得按当前业务参数计算或拼接得到的值，保存为FAQ 主记录摘要列表供后续使用。
        List<FaqSummary> items = jdbc.query(SUMMARY_SELECT + filter +
                        // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                        " ORDER BY f.updated_at DESC, f.id DESC LIMIT ? OFFSET ?",
                // 传入集合转换得到的参数数组，对应上方调用或结果构造中的参数。
                (rs, row) -> mapSummary(rs), pageArgs.toArray());
        // 构造并返回FAQ 分页结果对象，字段按下方实参组织。
        return new FaqPage(items, total == null ? 0 : total, page, size);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 查询 FAQ 主记录及其问答、知识版本和索引任务详情。
    public FaqDetail findDetail(long faqId) {
        // 取得按当前业务参数计算或拼接得到的值，保存为faqs供后续使用。
        List<FaqSummary> faqs = jdbc.query(SUMMARY_SELECT + " AND f.id = ?",
                // 传入按当前业务参数计算或拼接得到的值，对应上方调用或结果构造中的参数。
                (rs, row) -> mapSummary(rs), faqId);
        // 若faqs中没有记录，进入此分支处理。
        if (faqs.isEmpty()) {
            // 构造目标资源不存在错误。
            throw notFound();
        }
        // 查询FAQ 问答版本、知识版本、索引任务；按上限截取结果，动态值通过参数绑定传入。
        List<FaqVersionSummary> versions = jdbc.query("""
                SELECT v.id, v.version_no, v.question, v.answer, v.status,
                       v.knowledge_version_id, k.status AS knowledge_status,
                       j.id AS job_id, j.job_no, j.status AS job_status,
                       v.effective_from, v.effective_to, v.created_by,
                       v.approved_by, v.approved_at, v.created_at
                FROM ai_faq_version v
                LEFT JOIN ai_knowledge_version k ON k.id = v.knowledge_version_id
                LEFT JOIN ops_index_job j ON j.id = (
                    SELECT x.id FROM ops_index_job x
                    WHERE x.knowledge_version_id = v.knowledge_version_id
                      AND x.job_type = 'KNOWLEDGE_INDEX'
                    ORDER BY x.created_at DESC, x.id DESC LIMIT 1)
                WHERE v.faq_id = ?
                ORDER BY v.version_no DESC, v.id DESC
                """, (rs, row) -> new FaqVersionSummary(
                // 传入数据库列 id 的值、数据库列 version_no 的值，按上方方法或记录构造器的参数顺序绑定。
                rs.getLong("id"), rs.getInt("version_no"),
                // 传入数据库列 question 的值、数据库列 answer 的值、数据库列 status 的值，按上方方法或记录构造器的参数顺序绑定。
                rs.getString("question"), rs.getString("answer"), rs.getString("status"),
                // 传入读取可空 long 数据库列，避免 SQL NULL 被误当作零的结果、数据库列 knowledge_status 的值，按上方方法或记录构造器的参数顺序绑定。
                nullableLong(rs, "knowledge_version_id"), rs.getString("knowledge_status"),
                // 传入读取可空 long 数据库列，避免 SQL NULL 被误当作零的结果、数据库列 job_no 的值、数据库列 job_status 的值，按上方方法或记录构造器的参数顺序绑定。
                nullableLong(rs, "job_id"), rs.getString("job_no"), rs.getString("job_status"),
                // 传入查询结果中的数据库时间戳、查询结果中的数据库时间戳，按上方方法或记录构造器的参数顺序绑定。
                time(rs.getTimestamp("effective_from")), time(rs.getTimestamp("effective_to")),
                // 传入数据库列 created_by 的值、读取可空 long 数据库列，避免 SQL NULL 被误当作零的结果，按上方方法或记录构造器的参数顺序绑定。
                rs.getLong("created_by"), nullableLong(rs, "approved_by"),
                // 传入查询结果中的数据库时间戳、查询结果中的数据库时间戳，按上方方法或记录构造器的参数顺序绑定。
                time(rs.getTimestamp("approved_at")), time(rs.getTimestamp("created_at"))), faqId);
        // 构造并返回FAQ 详情及版本列表对象，字段按下方实参组织。
        return new FaqDetail(faqs.getFirst(), versions);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 检查关联商品仍存在且未被删除。
    public boolean productExists(long productId) {
        // 取得JDBC 数据库访问器经 queryForObject 处理得到的业务值，保存为指标计数供后续使用。
        Integer count = jdbc.queryForObject(
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "SELECT COUNT(*) FROM mall_product WHERE id = ? AND deleted_at IS NULL",
                // 传入当前表达式确定的业务值、productId，按上方方法或记录构造器的参数顺序绑定。
                Integer.class, productId);
        // 返回当前格式、状态、成员或数量检查的布尔判定。
        return count != null && count == 1;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 声明事务边界。
    @Transactional
    // 创建FAQ 问答与审核流程记录。
    public FaqDetail create(long faqId, String faqCode, Long productId, String title,
            // 接收版本 ID、FAQ 问题正文、FAQ 答案正文、业务生效起点，供本方法或记录组件使用。
            long versionId, String question, String answer, LocalDateTime effectiveFrom,
            // 接收业务生效终点、操作者 ID、审计采用的操作者角色，供本方法或记录组件使用。
            LocalDateTime effectiveTo, long actorId, String actorRole,
            // 接收请求链路标识、当前 UTC 时间，供本方法或记录组件使用。
            String traceId, LocalDateTime now) {
        // 向FAQ 主记录写入记录；动态值通过参数绑定传入。
        jdbc.update("""
                INSERT INTO ai_faq
                    (id, faq_code, product_id, title, status, created_by)
                VALUES (?, ?, ?, ?, 'ENABLED', ?)
                """, faqId, faqCode, productId, title, actorId);
        // 向FAQ 问答版本写入记录；动态值通过参数绑定传入。
        jdbc.update("""
                INSERT INTO ai_faq_version
                    (id, faq_id, version_no, question, answer, status,
                     effective_from, effective_to, created_by)
                VALUES (?, ?, 1, ?, ?, 'DRAFT', ?, ?, ?)
                """, versionId, faqId, question, answer, effectiveFrom, effectiveTo, actorId);
        // 传入持久化本次操作的审计信息的结果，对应上方调用或结果构造中的参数。
        audit(faqId, actorId, actorRole, traceId, "FAQ_CREATED", null,
                // 传入约定的文本或状态常量、零、当前 UTC 时间，按上方方法或记录构造器的参数顺序绑定。
                "DRAFT", 0, now);
        // 返回查询 FAQ 主记录及其问答、知识版本和索引任务详情的结果。
        return findDetail(faqId);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 声明事务边界。
    @Transactional
    // 校验 FAQ 预期版本并新增问答草稿版本。
    public FaqDetail createDraftVersion(long faqId, int expectedFaqVersion, long versionId,
            // 接收FAQ 问题正文、FAQ 答案正文、业务生效起点，供本方法或记录组件使用。
            String question, String answer, LocalDateTime effectiveFrom,
            // 接收业务生效终点、操作者 ID、审计采用的操作者角色，供本方法或记录组件使用。
            LocalDateTime effectiveTo, long actorId, String actorRole,
            // 接收请求链路标识、当前 UTC 时间，供本方法或记录组件使用。
            String traceId, LocalDateTime now) {
        // 取得锁定未删除 FAQ 并检查预期版本及启用状态的结果，保存为FAQ 主记录供后续使用。
        FaqState faq = lockFaq(faqId, expectedFaqVersion, true);
        // 取得JDBC 数据库访问器经 queryForObject 处理得到的业务值，保存为next供后续使用。
        Integer next = jdbc.queryForObject(
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "SELECT COALESCE(MAX(version_no), 0) + 1 FROM ai_faq_version WHERE faq_id = ?",
                // 传入当前表达式确定的业务值、FAQ ID，按上方方法或记录构造器的参数顺序绑定。
                Integer.class, faqId);
        // 向FAQ 问答版本写入记录；动态值通过参数绑定传入。
        jdbc.update("""
                INSERT INTO ai_faq_version
                    (id, faq_id, version_no, question, answer, status,
                     effective_from, effective_to, created_by)
                VALUES (?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?)
                """, versionId, faqId, next, question, answer, effectiveFrom, effectiveTo, actorId);
        // 传入按预期旧版本递增 FAQ 主记录版本，未成功则报告冲突的结果，对应上方调用或结果构造中的参数。
        bumpFaq(faqId, expectedFaqVersion);
        // 传入持久化本次操作的审计信息的结果，对应上方调用或结果构造中的参数。
        audit(faqId, actorId, actorRole, traceId, "FAQ_DRAFT_VERSION_CREATED",
                // 传入FAQ 主记录中的状态编码、约定的文本或状态常量、调用方预期的 FAQ 主记录版本、当前 UTC 时间，按上方方法或记录构造器的参数顺序绑定。
                faq.status(), "DRAFT", expectedFaqVersion, now);
        // 返回查询 FAQ 主记录及其问答、知识版本和索引任务详情的结果。
        return findDetail(faqId);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 声明事务边界。
    @Transactional
    // 仅允许更新仍为草稿且未审核关联知识的 FAQ 版本。
    public FaqDetail updateDraft(long faqId, long versionId, int expectedFaqVersion,
            // 接收FAQ 问题正文、FAQ 答案正文、业务生效起点，供本方法或记录组件使用。
            String question, String answer, LocalDateTime effectiveFrom,
            // 接收业务生效终点、操作者 ID、审计采用的操作者角色，供本方法或记录组件使用。
            LocalDateTime effectiveTo, long actorId, String actorRole,
            // 接收请求链路标识、当前 UTC 时间，供本方法或记录组件使用。
            String traceId, LocalDateTime now) {
        // 传入锁定未删除 FAQ 并检查预期版本及启用状态的结果，对应上方调用或结果构造中的参数。
        lockFaq(faqId, expectedFaqVersion, true);
        // 按条件更新FAQ 问答版本；动态值通过参数绑定传入。
        if (jdbc.update("""
                UPDATE ai_faq_version
                SET question = ?, answer = ?, effective_from = ?, effective_to = ?
                WHERE id = ? AND faq_id = ? AND status = 'DRAFT'
                  AND approved_by IS NULL AND knowledge_version_id IS NULL
                """, question, answer, effectiveFrom, effectiveTo, versionId, faqId) != 1) {
            // 构造状态或版本冲突错误，要求调用方刷新后重试。
            throw conflict();
        }
        // 传入按预期旧版本递增 FAQ 主记录版本，未成功则报告冲突的结果，对应上方调用或结果构造中的参数。
        bumpFaq(faqId, expectedFaqVersion);
        // 传入持久化本次操作的审计信息的结果，对应上方调用或结果构造中的参数。
        audit(faqId, actorId, actorRole, traceId, "FAQ_DRAFT_UPDATED",
                // 传入约定的文本或状态常量、约定的文本或状态常量、调用方预期的 FAQ 主记录版本、当前 UTC 时间，按上方方法或记录构造器的参数顺序绑定。
                "DRAFT", "DRAFT", expectedFaqVersion, now);
        // 返回查询 FAQ 主记录及其问答、知识版本和索引任务详情的结果。
        return findDetail(faqId);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 声明事务边界。
    @Transactional
    // 将合法 FAQ 草稿提交审核，并递增主记录版本。
    public FaqDetail submit(long faqId, long versionId, int expectedFaqVersion,
            // 接收操作者 ID、审计采用的操作者角色、请求链路标识、当前 UTC 时间，供本方法或记录组件使用。
            long actorId, String actorRole, String traceId, LocalDateTime now) {
        // 传入锁定未删除 FAQ 并检查预期版本及启用状态的结果，对应上方调用或结果构造中的参数。
        lockFaq(faqId, expectedFaqVersion, true);
        // 按条件更新FAQ 问答版本；动态值通过参数绑定传入。
        if (jdbc.update("""
                UPDATE ai_faq_version SET status = 'PENDING_REVIEW'
                WHERE id = ? AND faq_id = ? AND status = 'DRAFT'
                  AND approved_by IS NULL AND knowledge_version_id IS NULL
                """, versionId, faqId) != 1) {
            // 构造状态或版本冲突错误，要求调用方刷新后重试。
            throw conflict();
        }
        // 传入按预期旧版本递增 FAQ 主记录版本，未成功则报告冲突的结果，对应上方调用或结果构造中的参数。
        bumpFaq(faqId, expectedFaqVersion);
        // 传入持久化本次操作的审计信息的结果，对应上方调用或结果构造中的参数。
        audit(faqId, actorId, actorRole, traceId, "FAQ_SUBMITTED",
                // 传入约定的文本或状态常量、约定的文本或状态常量、调用方预期的 FAQ 主记录版本、当前 UTC 时间，按上方方法或记录构造器的参数顺序绑定。
                "DRAFT", "PENDING_REVIEW", expectedFaqVersion, now);
        // 返回查询 FAQ 主记录及其问答、知识版本和索引任务详情的结果。
        return findDetail(faqId);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 声明事务边界。
    @Transactional
    // 锁定待审 FAQ、限制提交人与审核人分离，关联知识版本并写入索引任务。
    public FaqApprovalResult approveAndEnqueue(long faqId, long faqVersionId,
            // 接收调用方预期的 FAQ 主记录版本、知识来源 ID、知识版本 ID，供本方法或记录组件使用。
            int expectedFaqVersion, long knowledgeSourceId, long knowledgeVersionId,
            // 接收索引任务 ID、知识索引任务业务编号、知识索引任务的幂等摘要，供本方法或记录组件使用。
            long indexJobId, String indexJobNo, byte[] idempotencyKey,
            // 接收组合后的问题与答案知识正文、正文的 SHA-256 摘要、操作者 ID、审计采用的操作者角色，供本方法或记录组件使用。
            String inlineContent, byte[] contentHash, long actorId, String actorRole,
            // 接收请求链路标识、当前 UTC 时间，供本方法或记录组件使用。
            String traceId, LocalDateTime now) {
        // 取得锁定未删除 FAQ 并检查预期版本及启用状态的结果，保存为FAQ 主记录供后续使用。
        FaqState faq = lockFaq(faqId, expectedFaqVersion, true);
        // 取得锁定属于指定 FAQ 的问答版本的结果，保存为版本号供后续使用。
        FaqVersionState version = lockVersion(faqId, faqVersionId);
        // 要求问答版本待审核、未审核且未关联知识版本，并在下一行检查作者与审核人分离。
        if (!"PENDING_REVIEW".equals(version.status()) || version.approvedBy() != null
                // 已关联知识或当前审核人就是提交作者时拒绝，避免重复审核及作者自审。
                || version.knowledgeVersionId() != null || version.createdBy() == actorId) {
            // 构造状态或版本冲突错误，要求调用方刷新后重试。
            throw conflict();
        }
        // 由稳定 FAQ 业务编号形成知识来源编号，同一 FAQ 的新版本复用同一来源。
        String sourceCode = "FAQ-" + faq.faqCode();
        // 查询知识来源；使用行锁串行化并发修改，动态值通过参数绑定传入。
        List<Long> sourceIds = jdbc.query("""
                SELECT id FROM ai_knowledge_source
                WHERE source_code = ? AND source_type = 'FAQ' AND deleted_at IS NULL
                FOR UPDATE
                """, (rs, row) -> rs.getLong(1), sourceCode);
        // 声明知识来源 ID，用于当前请求、记录组件或方法参数传递。
        long sourceId;
        // 若已存在的知识来源 ID 列表中没有记录，进入此分支处理。
        if (sourceIds.isEmpty()) {
            // 向知识来源写入记录；动态值通过参数绑定传入。
            jdbc.update("""
                    INSERT INTO ai_knowledge_source
                        (id, source_code, product_id, source_type, title, description,
                         status, created_by)
                    VALUES (?, ?, ?, 'FAQ', ?, 'Reviewed FAQ knowledge', 'ENABLED', ?)
                    """, knowledgeSourceId, sourceCode, faq.productId(), faq.title(), actorId);
            // 更新知识来源 ID为知识来源 ID。
            sourceId = knowledgeSourceId;
        // 前一条件未满足时采用另一条业务处理路径。
        } else {
            // 更新知识来源 ID为已存在的知识来源 ID 列表中的getFirst。
            sourceId = sourceIds.getFirst();
            // 查询知识来源；动态值通过参数绑定传入。
            Integer enabled = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM ai_knowledge_source
                    WHERE id = ? AND status = 'ENABLED' AND product_id <=> ?
                    """, Integer.class, sourceId, faq.productId());
            // 若关联记录是否满足启用条件为空，进入此分支处理。
            if (enabled == null || enabled != 1) {
                // 构造状态或版本冲突错误，要求调用方刷新后重试。
                throw conflict();
            }
        }
        // 取得JDBC 数据库访问器经 queryForObject 处理得到的业务值，保存为递增的内容版本号供后续使用。
        Integer versionNo = jdbc.queryForObject(
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "SELECT COALESCE(MAX(version_no), 0) + 1 FROM ai_knowledge_version WHERE source_id = ?",
                // 传入当前表达式确定的业务值、知识来源 ID，按上方方法或记录构造器的参数顺序绑定。
                Integer.class, sourceId);
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 向知识版本写入记录；动态值通过参数绑定传入。
            jdbc.update("""
                    INSERT INTO ai_knowledge_version
                        (id, source_id, version_no, file_id, inline_content,
                         content_hash, status)
                    VALUES (?, ?, ?, NULL, ?, ?, 'UPLOADED')
                    """, knowledgeVersionId, sourceId, versionNo, inlineContent, contentHash);
            // 向索引任务写入记录；动态值通过参数绑定传入。
            jdbc.update("""
                    INSERT INTO ops_index_job
                        (id, job_no, idempotency_key, job_type,
                         knowledge_version_id, stage, status, requested_by)
                    VALUES (?, ?, ?, 'KNOWLEDGE_INDEX', ?, 'PENDING', 'PENDING', ?)
                    """, indexJobId, indexJobNo, idempotencyKey, knowledgeVersionId, actorId);
        // 将唯一约束竞争转换为状态冲突，避免并发发布被误报为内部错误。
        } catch (DuplicateKeyException exception) {
            // 构造状态或版本冲突错误，要求调用方刷新后重试。
            throw conflict();
        }
        // 按条件更新FAQ 问答版本；动态值通过参数绑定传入。
        if (jdbc.update("""
                UPDATE ai_faq_version
                SET approved_by = ?, approved_at = ?, knowledge_version_id = ?
                WHERE id = ? AND faq_id = ? AND status = 'PENDING_REVIEW'
                  AND approved_by IS NULL AND knowledge_version_id IS NULL
                """, actorId, now, knowledgeVersionId, faqVersionId, faqId) != 1) {
            // 构造状态或版本冲突错误，要求调用方刷新后重试。
            throw conflict();
        }
        // 传入按预期旧版本递增 FAQ 主记录版本，未成功则报告冲突的结果，对应上方调用或结果构造中的参数。
        bumpFaq(faqId, expectedFaqVersion);
        // 记录审核通过审计；此时仅已创建索引任务，问答版本仍等待索引流程完成生效。
        audit(faqId, actorId, actorRole, traceId, "FAQ_REVIEW_APPROVED",
                // 传入约定的文本或状态常量、约定的文本或状态常量、调用方预期的 FAQ 主记录版本、当前 UTC 时间，按上方方法或记录构造器的参数顺序绑定。
                "PENDING_REVIEW", "INDEXING_PENDING", expectedFaqVersion, now);
        // 构造并返回FAQ 审核与知识索引入队结果对象，字段按下方实参组织。
        return new FaqApprovalResult(findDetail(faqId), sourceId,
                // 传入知识版本 ID、索引任务 ID、知识索引任务业务编号，按上方方法或记录构造器的参数顺序绑定。
                knowledgeVersionId, indexJobId, indexJobNo);
    }

    // 锁定未删除 FAQ 并检查预期版本及启用状态。
    private FaqState lockFaq(long faqId, int expectedVersion, boolean requireEnabled) {
        // 查询FAQ 主记录；使用行锁串行化并发修改，动态值通过参数绑定传入。
        List<FaqState> rows = jdbc.query("""
                SELECT id, faq_code, product_id, title, status, version
                FROM ai_faq WHERE id = ? AND deleted_at IS NULL FOR UPDATE
                """, (rs, row) -> new FaqState(rs.getLong("id"), rs.getString("faq_code"),
                // 传入读取可空 long 数据库列，避免 SQL NULL 被误当作零的结果、数据库列 title 的值，按上方方法或记录构造器的参数顺序绑定。
                nullableLong(rs, "product_id"), rs.getString("title"),
                // 传入数据库列 status 的值、数据库列 version 的值，按上方方法或记录构造器的参数顺序绑定。
                rs.getString("status"), rs.getInt("version")), faqId);
        // 若FAQ 问答与审核流程记录列表中没有记录，立即返回或拒绝继续处理。
        if (rows.isEmpty()) throw notFound();
        // 取得FAQ 问答与审核流程记录列表中的getFirst，保存为加锁后读到的状态供后续使用。
        FaqState state = rows.getFirst();
        // 若实际版本不匹配调用方预期，或条件更新已被其他请求抢先完成，进入此分支处理。
        if (state.version() != expectedVersion
                // 继续以或组合条件：加锁后读到的状态经 status 处理得到的业务值。
                || (requireEnabled && !"ENABLED".equals(state.status()))) throw conflict();
        // 返回加锁后读到的状态。
        return state;
    }

    // 锁定属于指定 FAQ 的问答版本。
    private FaqVersionState lockVersion(long faqId, long versionId) {
        // 查询FAQ 问答版本；使用行锁串行化并发修改，动态值通过参数绑定传入。
        List<FaqVersionState> rows = jdbc.query("""
                SELECT id, status, created_by, approved_by, knowledge_version_id
                FROM ai_faq_version WHERE id = ? AND faq_id = ? FOR UPDATE
                """, (rs, row) -> new FaqVersionState(rs.getLong("id"), rs.getString("status"),
                // 传入数据库列 created_by 的值、读取可空 long 数据库列，避免 SQL NULL 被误当作零的结果，按上方方法或记录构造器的参数顺序绑定。
                rs.getLong("created_by"), nullableLong(rs, "approved_by"),
                // 传入读取可空 long 数据库列，避免 SQL NULL 被误当作零的结果，对应上方调用或结果构造中的参数。
                nullableLong(rs, "knowledge_version_id")), versionId, faqId);
        // 若FAQ 问答与审核流程记录列表中没有记录，立即返回或拒绝继续处理。
        if (rows.isEmpty()) throw conflict();
        // 返回FAQ 问答与审核流程记录列表中的getFirst。
        return rows.getFirst();
    }

    // 按预期旧版本递增 FAQ 主记录版本，未成功则报告冲突。
    private void bumpFaq(long faqId, int expectedVersion) {
        // 若按当前业务参数计算或拼接得到的值，进入此分支处理。
        if (jdbc.update("UPDATE ai_faq SET version = version + 1 WHERE id = ? AND version = ?",
                // 传入FAQ ID、当前数据与业务边界比较所得的判定，按上方方法或记录构造器的参数顺序绑定。
                faqId, expectedVersion) != 1) throw conflict();
    }

    // 持久化本次操作的审计信息。
    private void audit(long faqId, long actorId, String actorRole, String traceId,
            // 接收被验证的调用或审计动作、变更前的状态、变更后的状态、FAQ 主记录版本、当前 UTC 时间，供本方法或记录组件使用。
            String action, String before, String after, int faqVersion, LocalDateTime now) {
        // 向审计日志写入记录；动态值通过参数绑定传入。
        jdbc.update("""
                INSERT INTO sys_audit_log
                    (id, trace_id, actor_user_id, actor_role_code, action_code,
                     target_type, target_id, result_code, before_json, after_json, created_at)
                VALUES (?, ?, ?, ?, ?, 'AI_FAQ', ?, 'SUCCESS',
                    JSON_OBJECT('status', ?, 'faqVersion', ?),
                    JSON_OBJECT('status', ?, 'faqVersion', ?), ?)
                """, IdWorker.getId(), traceId, actorId, actorRole, action,
                // 传入ID 的无符号十进制文本，避免前端数字精度丢失、变更前的状态、FAQ 主记录版本，按上方方法或记录构造器的参数顺序绑定。
                Long.toUnsignedString(faqId), before, faqVersion,
                // 传入变更后的状态、根据按当前业务参数计算或拼接得到的值选择零或一、当前 UTC 时间，按上方方法或记录构造器的参数顺序绑定。
                after, faqVersion + ("FAQ_CREATED".equals(action) ? 0 : 1), now);
    }

    // 把 JDBC 结果列映射为 FAQ 摘要。
    private FaqSummary mapSummary(java.sql.ResultSet rs) throws java.sql.SQLException {
        // 构造并返回FAQ 主记录摘要对象，字段按下方实参组织。
        return new FaqSummary(rs.getLong("id"), rs.getString("faq_code"),
                // 传入读取可空 long 数据库列，避免 SQL NULL 被误当作零的结果、数据库列 title 的值、数据库列 status 的值，按上方方法或记录构造器的参数顺序绑定。
                nullableLong(rs, "product_id"), rs.getString("title"), rs.getString("status"),
                // 传入数据库列 version 的值、读取可空 int 数据库列，避免 SQL NULL 被误当作零的结果，按上方方法或记录构造器的参数顺序绑定。
                rs.getInt("version"), nullableInt(rs, "active_version_no"),
                // 传入读取可空 int 数据库列，避免 SQL NULL 被误当作零的结果、数据库列 latest_version_status 的值，按上方方法或记录构造器的参数顺序绑定。
                nullableInt(rs, "latest_version_no"), rs.getString("latest_version_status"),
                // 传入查询结果中的数据库时间戳，对应上方调用或结果构造中的参数。
                time(rs.getTimestamp("updated_at")));
    }

    // 读取可空 long 数据库列，避免 SQL NULL 被误当作零。
    private static Long nullableLong(java.sql.ResultSet rs, String name) throws java.sql.SQLException {
        // 取得数据库列 对应字段 的值，保存为当前待校验值供后续使用。
        long value = rs.getLong(name);
        // 返回根据JDBC 当前结果行中的wasNull选择空值或当前待校验值。
        return rs.wasNull() ? null : value;
    }

    // 读取可空 int 数据库列，避免 SQL NULL 被误当作零。
    private static Integer nullableInt(java.sql.ResultSet rs, String name) throws java.sql.SQLException {
        // 取得数据库列 对应字段 的值，保存为当前待校验值供后续使用。
        int value = rs.getInt(name);
        // 返回根据JDBC 当前结果行中的wasNull选择空值或当前待校验值。
        return rs.wasNull() ? null : value;
    }

    // 将可空数据库时间戳转换为业务本地时间。
    private static LocalDateTime time(Timestamp value) {
        // 返回当前格式、状态、成员或数量检查的布尔判定。
        return value == null ? null : value.toLocalDateTime();
    }

    // 构造目标资源不存在错误。
    private ApiException notFound() {
        // 返回资源不存在错误对应的异常对象。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "FAQ was not found.");
    }

    // 构造状态或版本冲突错误，要求调用方刷新后重试。
    private ApiException conflict() {
        // 返回状态或版本冲突错误对应的异常对象。
        return new ApiException(ErrorCode.STATE_CONFLICT,
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "FAQ changed, is ineligible for this operation, or review separation was violated.");
    }

    // 以不可变记录承载FAQ 问答与审核流程的 FaqState，供层间传递或形成快照。
    private record FaqState(long id, String faqCode, Long productId,
            // 接收FAQ 标题、状态编码、版本号，供本方法或记录组件使用。
            String title, String status, int version) { }
    // 以不可变记录承载FAQ 问答与审核流程的 FaqVersionState，供层间传递或形成快照。
    private record FaqVersionState(long id, String status, long createdBy,
            // 接收审核人 ID、知识版本 ID，供本方法或记录组件使用。
            Long approvedBy, Long knowledgeVersionId) { }
}
