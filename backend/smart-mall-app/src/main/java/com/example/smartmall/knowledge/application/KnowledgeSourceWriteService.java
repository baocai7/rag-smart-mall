// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 IdWorker：数据库记录唯一标识生成。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 KnowledgeSourceSummary：知识源基础信息、乐观锁版本和内容版本统计。
import com.example.smartmall.knowledge.domain.KnowledgeSourceSummary;
// 引入 KnowledgeSourceWriteRepository：定义KnowledgeSource的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeSourceWriteRepository;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 Locale：集合、可选值及数据校验。
import java.util.Locale;
// 引入 Set：集合、可选值及数据校验。
import java.util.Set;
// 引入 Pattern：集合、可选值及数据校验。
import java.util.regex.Pattern;
// 引入 DuplicateKeyException：DuplicateKeyException 提供的类型或方法支持。
import org.springframework.dao.DuplicateKeyException;
// 引入 DataAccessException：DataAccessException 提供的类型或方法支持。
import org.springframework.dao.DataAccessException;
// 引入 TransactionException：Spring 事务边界与隔离控制。
import org.springframework.transaction.TransactionException;
// 引入 Isolation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Isolation;
// 引入 TraceContext：请求追踪标识读取与生成。
import com.example.smartmall.shared.trace.TraceContext;
// 引入 TraceIdGenerator：请求追踪标识读取与生成。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 Clock：UTC 时间、时长和租约截止时间计算。
import java.time.Clock;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 ZoneOffset：UTC 时间、时长和租约截止时间计算。
import java.time.ZoneOffset;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 Propagation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

// 注册由 Spring 注入的业务服务。
@Service
// 在乐观锁和当前管理权限保护下创建知识源、更新基础信息或启停，并记录前后快照审计。
public class KnowledgeSourceWriteService {

    // 计算并保存 CODE（CODE）：Pattern.compile("[A-Z][A-Z0-9_-]{0,63}")。
    private static final Pattern CODE = Pattern.compile("[A-Z][A-Z0-9_-]{0,63}");
    // 允许的文档扩展名或知识源类型白名单。
    private static final Set<String> TYPES = Set.of(
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            "MANUAL", "FAQ", "PRODUCT_SPEC", "AFTER_SALE_POLICY", "OTHER");

    // 声明或接收 repository：知识源基础信息与审计写入仓储。
    private final KnowledgeSourceWriteRepository repository;

    // 声明或接收 authorization：知识管理实时权限校验服务。
    private final KnowledgeManagementAuthorization authorization;
    // 声明或接收 traces：追踪标识生成器。
    private final TraceIdGenerator traces;
    // 声明或接收 clock：可替换的时间来源。
    private final Clock clock;

    // 构造KnowledgeSourceWriteService，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeSourceWriteService(KnowledgeSourceWriteRepository repository,
            // 声明或接收 authorization：知识管理实时权限校验服务；traces：追踪标识生成器；clock：可替换的时间来源。
            KnowledgeManagementAuthorization authorization, TraceIdGenerator traces, Clock clock) {
        // 保存构造依赖：知识源基础信息与审计写入仓储。
        this.repository=repository;
        // 保存构造依赖：知识管理实时权限校验服务。
        this.authorization=authorization;
        // 保存构造依赖：追踪标识生成器。
        this.traces=traces;
        // 保存构造依赖：可替换的时间来源。
        this.clock=clock;
    }

    // 使用独立短事务，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 校验基础字段和当前权限后创建知识源并写审计。
    public KnowledgeSourceSummary create(String codeValue, String productIdValue,
            // 声明或接收 typeValue：请求中的知识源类型；titleValue：请求中的知识标题；descriptionValue：请求中的说明值。
            String typeValue, String titleValue, String descriptionValue) {
        // 计算并保存 code（业务编码或错误码）：codeValue == null ? "" : codeValue.trim().toUpperCase(Locale.ROOT)（请求中的知识源编码）。
        String code = codeValue == null ? "" : codeValue.trim().toUpperCase(Locale.ROOT);
        // 根据业务编码或错误码判断是否进入本分支（!CODE.matcher(code).matches())）。
        if (!CODE.matcher(code).matches()) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("sourceCode must match [A-Z][A-Z0-9_-]{0,63}.");
        }
        // 计算并保存 type（规范化后的类型）：typeValue == null ? "" : typeValue.trim().toUpperCase(Locale.ROOT)（请求中的知识源类型）。
        String type = typeValue == null ? "" : typeValue.trim().toUpperCase(Locale.ROOT);
        // 根据规范化后的类型判断是否进入本分支（!TYPES.contains(type))）。
        if (!TYPES.contains(type)) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("sourceType is not supported.");
        }
        // 计算并保存 title（知识标题）：titleValue == null ? "" : titleValue.trim()（请求中的知识标题）。
        String title = titleValue == null ? "" : titleValue.trim();
        // 根据知识标题判断是否进入本分支（title.isEmpty() || title.length() > 255)）。
        if (title.isEmpty() || title.length() > 255) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("title must contain 1 to 255 characters.");
        }
        // 计算并保存 description（知识源说明）：descriptionValue == null ? null : descriptionValue.trim()（请求中的说明值）。
        String description = descriptionValue == null ? null : descriptionValue.trim();
        // 根据知识源说明判断是否进入本分支（description != null && description.length() > 1000)）。
        if (description != null && description.length() > 1000) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("description must not exceed 1000 characters.");
        }
        // 根据知识源说明判断是否进入本分支（description != null && description.isEmpty())）。
        if (description != null && description.isEmpty()) {
            // 更新 description（知识源说明）为空值。
            description = null;
        }
        // 计算并保存 productId（关联商品标识）：parseProductId(productIdValue)（请求中的商品绑定值）。
        Long productId = parseProductId(productIdValue);
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 actor（当前操作身份）：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
            var actor = authorization.requireManager();
            // 根据知识源基础信息与审计写入仓储判断是否进入本分支（productId != null && !repository.productAvailable(productId))）。
            if (productId != null && !repository.productAvailable(productId)) {
                // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                authorization.recheck(actor);
                // 授权范围内未找到目标。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Product was not found.");
            }
            // 计算并保存 id（记录标识）：新分配的雪花标识。
            long id = IdWorker.getId();
            // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
            try {
                // 把本次分配的标识及业务字段写入对应持久化记录。
                repository.insert(id, code, productId, type, title, description, actor.userId());
            }
            // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
            catch (DuplicateKeyException exception) {
                // 当前状态或并发版本与预期不符。
                throw new ApiException(ErrorCode.STATE_CONFLICT, "Knowledge source code already exists.");
            }
            // 返回读取未删除知识源及历史版本数量和生效版本摘要。
            return finish(actor, null, repository.findById(id), "KNOWLEDGE_SOURCE_CREATED");
        }
        // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
        catch (DataAccessException | TransactionException exception) {
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw KnowledgeManagementAuthorization.unavailable();
        }
    }

    // 使用独立短事务，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 在尚未接收版本且乐观锁匹配时调整知识源商品绑定。
    public KnowledgeSourceSummary updateProduct(long sourceId, String productIdValue,
            // 声明或接收 expectedVersion：请求携带的预期乐观锁版本。
            int expectedVersion) {
        // 知识源乐观锁版本必须与请求快照一致。
        if (sourceId <= 0 || expectedVersion < 0 || expectedVersion == Integer.MAX_VALUE) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("sourceId and version must be valid non-negative values.");
        }
        // 计算并保存 productId（关联商品标识）：parseProductId(productIdValue)（请求中的商品绑定值）。
        Long productId = parseProductId(productIdValue);
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 actor（当前操作身份）：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
            var actor = authorization.requireManager();
            // 计算并保存 current（本次读取的当前状态）：读取未删除知识源及历史版本数量和生效版本摘要。
            KnowledgeSourceSummary current = repository.findById(sourceId);
            // 根据本次读取的当前状态判断是否进入本分支（current == null)）。
            if (current == null) {
                // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                authorization.recheck(actor);
                // 授权范围内未找到目标。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge source was not found.");
            }
            // 知识源乐观锁版本必须与请求快照一致。
            if (current.version() != expectedVersion) {
                // 当前状态或并发版本与预期不符。
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "Knowledge source was changed by another request.");
            }
            // 根据知识源基础信息与审计写入仓储判断是否进入本分支（repository.hasVersion(sourceId))）。
            if (repository.hasVersion(sourceId)) {
                // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                authorization.recheck(actor);
                // 输入文件或业务条件违反规则。
                throw new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION,
                        "Knowledge source product cannot change after a version is received.");
            }
            // 根据知识源基础信息与审计写入仓储判断是否进入本分支（productId != null && !repository.productAvailable(productId))）。
            if (productId != null && !repository.productAvailable(productId)) {
                // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                authorization.recheck(actor);
                // 授权范围内未找到目标。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Product was not found.");
            }
            // 知识源乐观锁版本必须与请求快照一致。
            if (!repository.updateProduct(sourceId, productId, expectedVersion)) {
                // 当前状态或并发版本与预期不符。
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "Knowledge source was changed by another request.");
            }
            // 返回读取未删除知识源及历史版本数量和生效版本摘要。
            return finish(actor, current, repository.findById(sourceId), "KNOWLEDGE_SOURCE_PRODUCT_UPDATED");
        }
        // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
        catch (DataAccessException | TransactionException exception) {
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw KnowledgeManagementAuthorization.unavailable();
        }
    }

    // 使用独立短事务，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 仅在未接收内容版本时按乐观锁更新知识源类型、标题和说明。
    public KnowledgeSourceSummary updateMetadata(long sourceId, String typeValue, String titleValue,
            // 声明或接收 descriptionValue：请求中的说明值；expectedVersion：请求携带的预期乐观锁版本。
            String descriptionValue, int expectedVersion) {
        // 知识源乐观锁版本必须与请求快照一致。
        if (sourceId <= 0 || expectedVersion < 0 || expectedVersion == Integer.MAX_VALUE) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("sourceId and version must be valid non-negative values.");
        }
        // 计算并保存 type（规范化后的类型）：typeValue == null ? "" : typeValue.trim().toUpperCase(Locale.ROOT)（请求中的知识源类型）。
        String type = typeValue == null ? "" : typeValue.trim().toUpperCase(Locale.ROOT);
        // 根据规范化后的类型判断是否进入本分支（!TYPES.contains(type))）。
        if (!TYPES.contains(type)) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("sourceType is not supported.");
        }
        // 计算并保存 title（知识标题）：titleValue == null ? "" : titleValue.trim()（请求中的知识标题）。
        String title = titleValue == null ? "" : titleValue.trim();
        // 根据知识标题判断是否进入本分支（title.isEmpty() || title.length() > 255)）。
        if (title.isEmpty() || title.length() > 255) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("title must contain 1 to 255 characters.");
        }
        // 计算并保存 description（知识源说明）：descriptionValue == null ? null : descriptionValue.trim()（请求中的说明值）。
        String description = descriptionValue == null ? null : descriptionValue.trim();
        // 根据知识源说明判断是否进入本分支（description != null && description.length() > 1000)）。
        if (description != null && description.length() > 1000) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("description must not exceed 1000 characters.");
        }
        // 根据知识源说明判断是否进入本分支（description != null && description.isEmpty())）。
        if (description != null && description.isEmpty()) {
            // 更新 description（知识源说明）为空值。
            description = null;
        }
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 actor（当前操作身份）：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
            var actor = authorization.requireManager();
            // 计算并保存 current（本次读取的当前状态）：读取未删除知识源及历史版本数量和生效版本摘要。
            KnowledgeSourceSummary current = repository.findById(sourceId);
            // 根据本次读取的当前状态判断是否进入本分支（current == null)）。
            if (current == null) {
                // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                authorization.recheck(actor);
                // 授权范围内未找到目标。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge source was not found.");
            }
            // 知识源乐观锁版本必须与请求快照一致。
            if (current.version() != expectedVersion) {
                // 当前状态或并发版本与预期不符。
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "Knowledge source was changed by another request.");
            }
            // 根据知识源基础信息与审计写入仓储判断是否进入本分支（repository.hasVersion(sourceId))）。
            if (repository.hasVersion(sourceId)) {
                // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                authorization.recheck(actor);
                // 输入文件或业务条件违反规则。
                throw new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION,
                        "Knowledge source metadata cannot change after a version is received.");
            }
            // 知识源乐观锁版本必须与请求快照一致。
            if (!repository.updateMetadata(sourceId, type, title, description, expectedVersion)) {
                // 当前状态或并发版本与预期不符。
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "Knowledge source was changed by another request.");
            }
            // 返回读取未删除知识源及历史版本数量和生效版本摘要。
            return finish(actor, current, repository.findById(sourceId), "KNOWLEDGE_SOURCE_METADATA_UPDATED");
        }
        // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
        catch (DataAccessException | TransactionException exception) {
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw KnowledgeManagementAuthorization.unavailable();
        }
    }

    // 使用独立短事务，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 按乐观锁启停知识源，停用时同时阻止未完成索引任务继续。
    public KnowledgeSourceSummary updateStatus(long sourceId, String statusValue,
            // 声明或接收 expectedVersion：请求携带的预期乐观锁版本。
            int expectedVersion) {
        // 知识源乐观锁版本必须与请求快照一致。
        if (sourceId <= 0 || expectedVersion < 0 || expectedVersion == Integer.MAX_VALUE) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("sourceId and version must be valid non-negative values.");
        }
        // 计算并保存 status（业务状态）：statusValue == null ? "" : statusValue.trim().toUpperCase(Locale.ROOT)（请求中的目标状态）。
        String status = statusValue == null ? "" : statusValue.trim().toUpperCase(Locale.ROOT);
        // 根据业务状态判断是否进入本分支（!Set.of("ENABLED", "DISABLED").contains(status))）。
        if (!Set.of("ENABLED", "DISABLED").contains(status)) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("status must be ENABLED or DISABLED.");
        }
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 actor（当前操作身份）：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
            var actor = authorization.requireManager();
            // 计算并保存 current（本次读取的当前状态）：读取未删除知识源及历史版本数量和生效版本摘要。
            KnowledgeSourceSummary current = repository.findById(sourceId);
            // 根据本次读取的当前状态判断是否进入本分支（current == null)）。
            if (current == null) {
                // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                authorization.recheck(actor);
                // 授权范围内未找到目标。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge source was not found.");
            }
            // 知识源乐观锁版本必须与请求快照一致。
            if (current.version() != expectedVersion) {
                // 当前状态或并发版本与预期不符。
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "Knowledge source was changed by another request.");
            }
            // 根据本次读取的当前状态判断是否进入本分支（status.equals(current.status()))）。
            if (status.equals(current.status())) {
                // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                authorization.recheck(actor);
                // 当前状态或并发版本与预期不符。
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "Knowledge source already has this status.");
            }
            // 知识源乐观锁版本必须与请求快照一致。
            if (!repository.updateStatus(sourceId, status, expectedVersion)) {
                // 当前状态或并发版本与预期不符。
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "Knowledge source was changed by another request.");
            }
            // 根据业务状态判断是否进入本分支（"DISABLED".equals(status))）。
            if ("DISABLED".equals(status)) {
                // 停用源时同步终结未完成索引任务并清除租约。
                repository.failUnfinishedIndexJobs(sourceId, LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
            }
            // 返回读取未删除知识源及历史版本数量和生效版本摘要。
            return finish(actor, current, repository.findById(sourceId), "KNOWLEDGE_SOURCE_STATUS_UPDATED");
        }
        // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
        catch (DataAccessException | TransactionException exception) {
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw KnowledgeManagementAuthorization.unavailable();
        }
    }

    // 获取写后快照并复核实际授权角色，写入审计后再次检查权限。
    private KnowledgeSourceSummary finish(KnowledgeManagementAuthorization.Manager actor,
            // 声明或接收 before：操作前快照；after：操作后快照；action：业务或审计操作。
            KnowledgeSourceSummary before,KnowledgeSourceSummary after,String action) {
        // 根据操作后快照判断是否进入本分支（after==null）；条件触发则当前状态或并发版本与预期不符。
        if(after==null)throw new ApiException(ErrorCode.STATE_CONFLICT,"Knowledge source changed during the request.");
        // 计算并保存 current（本次读取的当前状态）：重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        var current=authorization.recheck(actor);
        // 把知识源变更前后的完整业务快照与实际操作身份写审计。
        repository.auditSource(current.userId(),current.role(),TraceContext.currentTraceId().orElseGet(traces::next),
                // 为当前构造或调用提供业务或审计操作、操作前快照、操作后快照。
                action,before,after);
        // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        authorization.recheck(actor);
        // 返回操作后快照。
        return after;
    }

    // 解析可空商品绑定标识，非空时要求支持范围内正整数。
    private Long parseProductId(String value) {
        // 根据待校验值判断是否进入本分支（value == null)）。
        if (value == null) {
            // 返回空值表示没有可确认的目标或提交结果，调用方必须按缺失分支处理。
            return null;
        }
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 id（记录标识）：Long.parseUnsignedLong(value.trim())（待校验值）。
            long id = Long.parseUnsignedLong(value.trim());
            // 条件 id <= 0) 决定当前分支。
            if (id <= 0) {
                // 把格式、符号或数值溢出纳入标识校验失败处理。
                throw new NumberFormatException();
            }
            // 返回记录标识。
            return id;
        }
        // 把格式错误和数值溢出统一映射为参数校验失败。
        catch (NumberFormatException exception) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("productId must be a positive integer within the supported ID range.");
        }
    }

    // 构造输入字段或业务规则校验失败的错误。
    private ApiException invalid(String message) {
        // 参数格式或边界不符合接口约定。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
