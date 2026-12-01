// 知识管理模块：数据库和外部依赖适配。
package com.example.smartmall.knowledge.infrastructure;

// 引入 *：知识模块领域模型与持久化端口。
import com.example.smartmall.knowledge.domain.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 JsonProcessingException：严格 JSON 解析与请求字段校验。
import com.fasterxml.jackson.core.JsonProcessingException;
// 引入 *：严格 JSON 解析与请求字段校验。
import com.fasterxml.jackson.databind.*;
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
// 仅从匹配用户、操作和确认摘要的历史审计构建提交回执，独立返回当前版本状态。
public class JdbcKnowledgeVersionActionReceiptRepository implements KnowledgeVersionActionReceiptRepository {
    // 严格 JSON 读取器，拒绝重复键及根节点之后的多余内容。
    private static final ObjectMapper JSON = new ObjectMapper();
    // 声明或接收 jdbc：JDBC 数据库访问器。
    private final JdbcTemplate jdbc;

    // 构造JdbcKnowledgeVersionActionReceiptRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcKnowledgeVersionActionReceiptRepository(JdbcTemplate jdbc) {
        // 保存构造依赖：JDBC 数据库访问器。
        this.jdbc = jdbc;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 使用独立短事务读取数据，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, readOnly = true, timeout = 5)
    // 严格匹配原操作、用户与确认摘要的审计回执，同时独立查询当前状态，禁止从 ACTIVE 推断已提交。
    public KnowledgeVersionActionObservation observe(long actorId, KnowledgeVersionActionConsent consent) {
        // 根据本次操作用户标识判断是否进入本分支（actorId <= 0 || consent == null)）。
        if (actorId <= 0 || consent == null) {
            // 参数格式或边界不符合接口约定。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "A valid actor and original confirmed action are required.");
        }
        // 从 ai_knowledge_version、ai_knowledge_source 查询当前业务事实，使用占位符限定目标范围；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        var targets = jdbc.query("""
                SELECT v.source_id, v.status, s.version
                  FROM ai_knowledge_version v JOIN ai_knowledge_source s ON s.id=v.source_id
                 WHERE v.id=? AND s.deleted_at IS NULL
                """, (rs, row) -> new Target(rs.getLong(1), rs.getString(2), rs.getInt(3)), consent.versionId());
        // 根据目标版本与源状态查询结果判断是否进入本分支（targets.isEmpty()）；条件触发则授权范围内未找到目标。
        if (targets.isEmpty()) throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge version was not found.");
        // 计算并保存 target（目标数据）：targets.getFirst()（目标版本与源状态查询结果）。
        var target = targets.getFirst();
        // 计算并保存 action（业务或审计操作）：用户对目标、操作及源版本的明确确认中的明确确认的版本操作。
        String action = switch (consent.operation()) {
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case PUBLISH -> "KNOWLEDGE_VERSION_PUBLISHED";
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case ROLLBACK -> "KNOWLEDGE_VERSION_ROLLBACK";
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case DISABLE -> "KNOWLEDGE_VERSION_DISABLED";
        }
        ;
        // The existing target/time index narrows the history lookup. Never infer a receipt from current ACTIVE state.
        // 从 sys_audit_log 查询当前业务事实，使用占位符限定目标范围。SQL 文本块保持原样。
        var rows = jdbc.query("""
                SELECT id, created_at, actor_role_code, before_json, after_json
                  FROM sys_audit_log
                 WHERE target_type='AI_KNOWLEDGE_VERSION' AND target_id=? AND actor_user_id=?
                   AND action_code=? AND result_code='SUCCESS'
                   AND JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.confirmationSha256'))=?
                   AND NULLIF(JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.reasonSha256')),'null') <=> ?
                 ORDER BY created_at DESC, id DESC LIMIT 2
                """, (rs, row) -> {
                    // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
                    try {
                        // 返回数据库 id 列（记录标识）。
                        return receipt(rs.getLong("id"), rs.getObject("created_at", java.time.LocalDateTime.class),
                                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                                rs.getString("actor_role_code"), JSON.readTree(rs.getString("before_json")),
                                // 使用 启用严格解析的 JSON 读取器 的 readTree 处理当前参数，结果用于本段读取匹配原始确认内容的历史结果或探测私有对象当前事实。
                                JSON.readTree(rs.getString("after_json")), target.sourceId(), consent);
                    }
                    // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
                    catch (JsonProcessingException | IllegalArgumentException failure) {
                        // 拒绝将无法一致验证的历史审计解释为成功回执。
                        throw inconsistent();
                    }
                }
                // 使用 Long 的 toString 处理当前参数，结果用于本段读取匹配原始确认内容的历史结果或探测私有对象当前事实。
                , Long.toString(consent.versionId()), actorId, action, consent.confirmationSha256(), consent.reasonSha256());
        // 根据每页条数判断是否进入本分支（rows.size() > 1）；条件触发则拒绝将无法一致验证的历史审计解释为成功回执。
        if (rows.size() > 1) throw inconsistent();
        // 返回历史提交回执及另外观测到的当前源版本和内容状态。
        return new KnowledgeVersionActionObservation(rows.isEmpty() ? "UNCONFIRMED" : "COMMITTED",
                // 使用 数据库查询结果 的 isEmpty 处理当前参数，结果用于本段读取匹配原始确认内容的历史结果或探测私有对象当前事实。
                rows.isEmpty() ? null : rows.getFirst(), target.status(), target.sourceVersion());
    }

    // 严格验证审计前后状态、源版本、确认摘要及替换版本后构造回执。
    private KnowledgeVersionActionObservation.Receipt receipt(long id, java.time.LocalDateTime time, String role,
            // 声明或接收 before：操作前快照；after：操作后快照；sourceId：知识源标识；consent：用户对目标、操作及源版本的明确确认。
            JsonNode before, JsonNode after, long sourceId, KnowledgeVersionActionConsent consent) {
        // 计算并保存 oldStatus（操作前应有的版本状态）：用户对目标、操作及源版本的明确确认中的明确确认的版本操作。
        String oldStatus = switch (consent.operation()) {
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case PUBLISH -> "INDEXING";
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case ROLLBACK -> "DISABLED";
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case DISABLE -> "ACTIVE";
        }
        ;
        // 计算并保存 newStatus（操作后应有的版本状态）：用户对目标、操作及源版本的明确确认中的明确确认的版本操作。
        String newStatus = consent.operation() == KnowledgeVersionActionConsent.Operation.DISABLE ? "DISABLED" : "ACTIVE";
        // 根据当前有效角色判断是否进入本分支（id <= 0 || time == null || !("PLATFORM_ADMIN".equals(role) || "PRODUCT_OPERATOR".equals(role))）。
        if (id <= 0 || time == null || !("PLATFORM_ADMIN".equals(role) || "PRODUCT_OPERATOR".equals(role))
                // 根据操作前快照判断是否进入本分支（before == null || after == null || !before.isObject() || !after.isObject()）；此项与上方条件共同决定是否允许继续。
                || before == null || after == null || !before.isObject() || !after.isObject()
                // 根据操作前应有的版本状态判断是否进入本分支（!oldStatus.equals(before.path("status").asText()) || !newStatus.equals(after.path("status").asText())）；此项与上方条件共同决定是否允许继续。
                || !oldStatus.equals(before.path("status").asText()) || !newStatus.equals(after.path("status").asText())
                // 知识源乐观锁版本必须与请求快照一致；此项与上方条件共同决定是否允许继续。
                || !number(before.path("sourceVersion"), consent.expectedSourceVersion())
                // 知识源乐观锁版本必须与请求快照一致；此项与上方条件共同决定是否允许继续。
                || !number(after.path("sourceVersion"), consent.expectedSourceVersion() + 1)
                // 根据明确确认的版本操作判断是否进入本分支（!consent.operation().name().equals(after.path("confirmedAction").asText())）；此项与上方条件共同决定是否允许继续。
                || !consent.operation().name().equals(after.path("confirmedAction").asText())
                // 根据用户对目标、操作及源版本的明确确认判断是否进入本分支（!consent.confirmationSha256().equals(after.path("confirmationSha256").asText())）；此项与上方条件共同决定是否允许继续。
                || !consent.confirmationSha256().equals(after.path("confirmationSha256").asText())
                // 根据用户对目标、操作及源版本的明确确认判断是否进入本分支（!textOrNull(after, "reason", consent.reason()) || !textOrNull(after, "reasonSha256", consent.reasonSha256()))）；此项与上方条件共同决定是否允许继续。
                || !textOrNull(after, "reason", consent.reason()) || !textOrNull(after, "reasonSha256", consent.reasonSha256())) {
            // 拒绝将无法一致验证的历史审计解释为成功回执。
            throw inconsistent();
        }
        // 计算并保存 previous（先前生效的版本）：打开私有对象输入流，调用者负责关闭。
        var previous = after.get("replacedVersionId");
        // 根据先前生效的版本判断是否进入本分支（previous == null）；条件触发则拒绝将无法一致验证的历史审计解释为成功回执。
        if (previous == null) throw inconsistent();
        // 计算并保存 replaced（replaced）：空值。
        Long replaced = null;
        // 根据先前生效的版本判断是否进入本分支（!previous.isNull())）。
        if (!previous.isNull()) {
            // 根据先前生效的版本判断是否进入本分支（!previous.isTextual() || !previous.textValue().matches("[1-9][0-9]）；条件触发则拒绝将无法一致验证的历史审计解释为成功回执。
            if (!previous.isTextual() || !previous.textValue().matches("[1-9][0-9]{0,18}")) throw inconsistent();
            // 更新 replaced（replaced）为Long.parseLong(previous.textValue())（先前生效的版本）。
            replaced = Long.parseLong(previous.textValue());
            // 根据知识版本标识判断是否进入本分支（replaced == consent.versionId() || consent.operation() == KnowledgeVersionActionConsent.Operation.DISABLE）；条件触发则拒绝将无法一致验证的历史审计解释为成功回执。
            if (replaced == consent.versionId() || consent.operation() == KnowledgeVersionActionConsent.Operation.DISABLE) throw inconsistent();
        }
        // 返回Receipt 数据。
        return new KnowledgeVersionActionObservation.Receipt(id, time, new KnowledgeVersionActionResult(
                // 传入用户对目标、操作及源版本的明确确认的知识版本标识，供当前对象映射或边界校验使用。
                consent.versionId(), sourceId, newStatus, consent.expectedSourceVersion() + 1, replaced));
    }

    // 校验查询参数或 JSON 数值的类型、唯一性及数值边界。
    private boolean number(JsonNode value, int expected) {
        // 返回value.isIntegralNumber() && value.canConvertToInt() && value.intValue() == expected（待校验值、预期校验值）。
        return value.isIntegralNumber() && value.canConvertToInt() && value.intValue() == expected;
    }
    // 要求 JSON 字段保留真实空值或精确匹配预期文本。
    private boolean textOrNull(JsonNode object, String name, String expected) {
        // 计算并保存 value（待校验值）：打开私有对象输入流，调用者负责关闭。
        var value = object.get(name);
        // 返回本次业务参数的组合结果。
        return value != null && (expected == null ? value.isNull() : value.isTextual() && expected.equals(value.textValue()));
    }
    // 拒绝将无法一致验证的历史审计解释为成功回执。
    private ApiException inconsistent() {
        // 依赖故障，返回固定消息避免暴露内部细节。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Knowledge action result could not be verified.");
    }
    // 回执目标知识源和当前观测状态。
    private record Target(long sourceId, String status, int sourceVersion) {
    }
}
