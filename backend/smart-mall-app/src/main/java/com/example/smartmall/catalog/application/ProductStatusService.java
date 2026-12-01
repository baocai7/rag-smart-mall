// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入商品完整详情。
import com.example.smartmall.catalog.domain.ManagedProductDetail;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductStatusRepository;
// 引入加锁后的商品状态与版本。
import com.example.smartmall.catalog.domain.ProductStatusRepository.LockedProduct;
// 引入商品索引事件及聚合版本。
import com.example.smartmall.catalog.domain.ProductStatusRepository.ProductOutboxEvent;
// 引入状态流转的审计字段。
import com.example.smartmall.catalog.domain.ProductStatusRepository.ProductStatusAudit;
// 引入上架前类目、主图和 SKU 条件结果。
import com.example.smartmall.catalog.domain.ProductStatusRepository.PublicationReadiness;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入读取当前认证身份和角色。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入状态审计与索引事件的追踪标识。
import com.example.smartmall.shared.trace.TraceContext;
// 引入目录数据主键分配端口。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入JSON 编解码失败处理。
import com.fasterxml.jackson.core.JsonProcessingException;
// 引入JSON 编解码。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入可注入时钟，便于保持时间来源一致。
import java.time.Clock;
// 引入数据库使用的日期时间值。
import java.time.LocalDateTime;
// 引入UTC 时区转换。
import java.time.ZoneOffset;
// 引入稳定的多字段排序规则。
import java.util.Comparator;
// 引入不依赖系统语言的大小写规范化。
import java.util.Locale;
// 引入键值映射。
import java.util.Map;
// 引入去重集合。
import java.util.Set;
// 引入统一处理数据库访问故障。
import org.springframework.dao.DataAccessException;
// 引入Spring 应用服务注册注解。
import org.springframework.stereotype.Service;
// 引入统一处理事务故障。
import org.springframework.transaction.TransactionException;
// 引入事务隔离级别。
import org.springframework.transaction.annotation.Isolation;
// 引入事务传播方式。
import org.springframework.transaction.annotation.Propagation;
// 引入Spring 事务边界。
import org.springframework.transaction.annotation.Transactional;

// 注册为 Spring 应用服务，负责组合目录业务规则。
@Service
// 执行受控的商品状态流转：上架前核验类目、主图和 SKU，同一事务内更新商品、写入索引 Outbox 与状态审计。
public class ProductStatusService {

    // 商品草稿状态。
    private static final String DRAFT = "DRAFT";
    // 商品待审核状态。
    private static final String PENDING_REVIEW = "PENDING_REVIEW";
    // 商品已上架状态。
    private static final String ON_SALE = "ON_SALE";
    // 商品已下架状态。
    private static final String OFF_SALE = "OFF_SALE";

    // 限定草稿到待审核、待审核到上架、上架到下架、下架到待审核的状态流转。
    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = Map.of(
            DRAFT, Set.of(PENDING_REVIEW),
            PENDING_REVIEW, Set.of(ON_SALE),
            ON_SALE, Set.of(OFF_SALE),
            OFF_SALE, Set.of(PENDING_REVIEW));

    // 目录数据访问端口。
    private final ProductStatusRepository repository;
    // 商品管理详情与实时权限读取端口。
    private final ProductAdministrationRepository administrationRepository;
    // 业务标识生成器。
    private final TraceIdGenerator idGenerator;
    // JSON 序列化与解析工具。
    private final ObjectMapper objectMapper;
    // 可注入的时间来源。
    private final Clock clock;
    // 当前登录身份提供器。
    private final CurrentPrincipalProvider principals;

    // 注入商品处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public ProductStatusService(
            // 目录数据访问端口。
            ProductStatusRepository repository,
            // 商品管理详情与实时权限读取端口。
            ProductAdministrationRepository administrationRepository,
            // 业务标识生成器。
            TraceIdGenerator idGenerator,
            // JSON 序列化与解析工具。
            ObjectMapper objectMapper,
            // 可注入的时间来源。
            Clock clock,
            // 当前登录身份提供器。
            CurrentPrincipalProvider principals) {
        // 保存注入的目录数据访问端口。
        this.repository = repository;
        // 保存注入的商品管理详情与实时权限读取端口。
        this.administrationRepository = administrationRepository;
        // 保存注入的业务标识生成器。
        this.idGenerator = idGenerator;
        // 保存注入的JSON 序列化与解析工具。
        this.objectMapper = objectMapper;
        // 保存注入的可注入的时间来源。
        this.clock = clock;
        // 保存注入的当前登录身份提供器。
        this.principals = principals;
    }

    // 使用写事务，每次开启独立事务，读取已提交数据，超时 10 秒，由 Spring 管理提交与回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 提交商品目标状态、期望版本和操作者信息，执行受控状态流转。
    public ProductStatusChangeResult change(long productId, ChangeProductStatusCommand command) {
        // 设置目标状态：规范化目标商品状态并检查受支持的四种状态。
        String targetStatus = normalizeStatus(command.targetStatus());
        // 在事务内检查当前权限并完成商品读写，统一处理持久化故障。
        try {
            // 设置已通过权限校验的操作者 ID：重新核验登录身份与实时 catalog:manage 权限后得到的操作者 ID。
            long actor = authorize();
            // 命令中的操作者与当前登录用户不一致，拒绝代他人操作。
            if (actor != command.actorUserId()) {
                // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
                throw denied();
            }
            // 设置当前已读取的记录：加行锁读取目标商品，未命中时保留空结果。
            LockedProduct current = repository.findForUpdate(productId).orElse(null);
            // 目标记录不存在，先复核权限再返回不存在错误。
            if (current == null) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：目标目录资源不存在。
                throw notFound();
            }
            // 请求版本与当前记录不一致，阻止覆盖并发修改。
            if (current.version() != command.expectedVersion()) {
                // 抛出错误：商品版本已被其他请求修改。
                throw conflict("Product was changed by another request.");
            }
            // 当前状态不允许迁移到目标状态，拒绝跳过审核或非法流转。
            if (!ALLOWED_TRANSITIONS.getOrDefault(current.status(), Set.of()).contains(targetStatus)) {
                // 抛出错误：商品状态流转或上架前置条件不满足。
                throw ruleViolation(
                        // 向当前命令、记录或响应传入状态。
                        "Product status cannot change from " + current.status() + " to " + targetStatus + ".");
            }
            // 目标为上架状态，需要额外检查类目、主图和 SKU 条件。
            if (ON_SALE.equals(targetStatus)) {
                // 检查目标商品的所属类目、有效主图和启用 SKU，决定能否上架。
                PublicationReadiness readiness = repository.publicationReadiness(
                        // 向当前命令、记录或响应传入记录标识、类目 ID。
                        current.id(), current.categoryId());
                // 存在不满足的上架条件，复核权限后返回具体原因。
                if (!readiness.ready()) {
                    // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                    recheck(actor);
                    // 按未满足的类目、主图和 SKU 条件组装上架失败原因。
                    requirePublicationReadiness(readiness);
                }
            }

            // 设置当前 UTC 时间：由注入时钟取得当前时刻并按 UTC 转换的时间。
            LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
            // 设置变更后的商品版本：商品当前版本加一，作为本次索引事件和审计的目标版本。
            long nextVersion = current.version() + 1;
            // 使用 ID 与期望版本执行条件更新；没有修改成功时按并发版本冲突处理。
            if (!repository.updateStatus(
                    // 向当前命令、记录或响应传入记录标识、记录版本、命令中的操作者 ID。
                    current.id(), targetStatus, current.version(), command.actorUserId(), now)) {
                // 抛出错误：商品版本已被其他请求修改。
                throw conflict("Product was changed by another request.");
            }

            // 设置索引事件 ID：为本次新资源或事件生成唯一标识。
            String eventId = idGenerator.next();
            // 把商品版本与目标索引状态写入 Outbox，由异步任务同步搜索索引。
            repository.appendOutbox(new ProductOutboxEvent(
                    // 传入索引事件 ID。
                    eventId,
                    // 向当前命令、记录或响应传入记录标识。
                    current.id(),
                    // 传入变更后的商品版本。
                    nextVersion,
                    ON_SALE.equals(targetStatus) ? "PRODUCT_UPSERT" : "PRODUCT_DELETE",
                    // 向当前命令、记录或响应传入记录标识。
                    outboxPayload(current.id(), targetStatus, nextVersion),
                    // 传入当前 UTC 时间。
                    now));
            // 写入状态变更审计，记录操作者、角色和前后版本。
            repository.appendAudit(new ProductStatusAudit(
                    TraceContext.currentTraceId().orElseGet(idGenerator::next),
                    // 向当前命令、记录或响应传入命令中的操作者 ID。
                    command.actorUserId(),
                    // 向当前命令、记录或响应传入操作者角色集合。
                    auditRole(command.actorRoles()),
                    // 向当前命令、记录或响应传入记录标识。
                    current.id(),
                    // 向当前命令、记录或响应传入状态。
                    current.status(),
                    // 传入目标状态。
                    targetStatus,
                    // 向当前命令、记录或响应传入记录版本。
                    current.version(),
                    // 传入变更后的商品版本。
                    nextVersion,
                    // 传入当前 UTC 时间。
                    now));

            // 设置商品详情：从商品管理或公开仓储重新读取商品完整详情。
            ManagedProductDetail detail = administrationRepository.findDetail(current.id()).orElse(null);
            // 写入后无法重新读取商品详情，先复核权限再返回错误。
            if (detail == null) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：目标目录资源不存在。
                throw notFound();
            }
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
            // 返回商品详情与索引事件 ID。
            return new ProductStatusChangeResult(detail, eventId);
        // 将数据库或事务故障统一转换为依赖暂不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 抛出错误：数据库或事务依赖暂时不可用。
            throw unavailable();
        }
    }

    // 规范化目标商品状态并检查受支持的四种状态。
    private String normalizeStatus(String value) {
        // 设置状态：去掉两端空白并按固定区域规则统一为大写。
        String status = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        // 目标状态不属于草稿、待审核、上架、下架四种受支持值。
        if (!Set.of(DRAFT, PENDING_REVIEW, ON_SALE, OFF_SALE).contains(status)) {
            // 抛出错误：输入不满足字段约束。
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    "status must be DRAFT, PENDING_REVIEW, ON_SALE, or OFF_SALE.");
        }
        // 返回状态。
        return status;
    }

    // 汇总类目、主图与可售 SKU 不满足的上架条件，抛出业务规则错误。
    private void requirePublicationReadiness(PublicationReadiness readiness) {
        // 设置错误信息：用于逐段拼接文本的构造器。
        StringBuilder message = new StringBuilder("Product cannot be published:");
        // 所属类目未启用，将此原因加入上架失败信息。
        if (!readiness.categoryEnabled()) {
            // 将当前未满足的上架前置条件追加到错误信息。
            message.append(" category must be enabled;");
        }
        // 缺少有效主图，将此原因加入上架失败信息。
        if (!readiness.mainImageActive()) {
            // 将当前未满足的上架前置条件追加到错误信息。
            message.append(" an active main image is required;");
        }
        // 缺少启用 SKU，将此原因加入上架失败信息。
        if (!readiness.sellableSkuPresent()) {
            // 将当前未满足的上架前置条件追加到错误信息。
            message.append(" at least one enabled SKU is required;");
        }
        // 抛出错误：商品状态流转或上架前置条件不满足。
        throw ruleViolation(message.toString());
    }

    // 将商品 ID、状态和目标版本编码为索引事件 JSON 载荷。
    private String outboxPayload(long productId, String status, long targetVersion) {
        // 执行可能失败的解析、读取或编码，并在异常分支保持明确的失败语义。
        try {
            // 返回将当前结构编码成 JSON 字符串。
            return objectMapper.writeValueAsString(Map.of(
                    "productId", Long.toUnsignedString(productId),
                    "status", status,
                    "targetVersion", targetVersion));
        // JSON 编解码失败不能产生完整目录数据，按内部错误终止。
        } catch (JsonProcessingException exception) {
            // 抛出错误：数据编码或内部处理失败。
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "Product event could not be encoded.");
        }
    }

    // 按平台管理员、商品运营员的优先级选取审计角色，其余角色按名称排序取首个。
    private String auditRole(Set<String> roles) {
        // 操作者具有平台管理员角色，优先作为审计角色。
        if (roles.contains("PLATFORM_ADMIN")) {
            // 按平台管理员、商品运营员的优先级选取审计角色，其余角色按名称排序取首个。
            return "PLATFORM_ADMIN";
        }
        // 操作者具有商品运营角色，使用该角色进行审计。
        if (roles.contains("PRODUCT_OPERATOR")) {
            // 按平台管理员、商品运营员的优先级选取审计角色，其余角色按名称排序取首个。
            return "PRODUCT_OPERATOR";
        }
        // 按平台管理员、商品运营员的优先级选取审计角色，其余角色按名称排序取首个。
        return roles.stream().sorted(Comparator.naturalOrder()).findFirst().orElse(null);
    }

    // 再次授权并核对操作者未变化，使权限撤销或身份切换不会被本次查询结果掩盖。
    private void recheck(long actor) {
        // 再次授权后用户身份发生变化，拒绝本次结果。
        if (authorize() != actor) {
            // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
            throw denied();
        }
    }

    // 重新读取登录用户及当前目录管理权限，拒绝未登录或权限已失效的操作者。
    private long authorize() {
        // 设置已通过权限校验的操作者 ID：当前请求中已认证且用户 ID 有效的登录主体。
        long actor = principals.current().filter(p -> p.userId() > 0)
                // 缺少必要数据时抛出指定错误，避免以空值继续执行业务。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        // 当前用户已不具备目录管理权限，拒绝操作。
        if (!administrationRepository.mayManage(actor)) {
            // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
            throw denied();
        }
        // 返回已通过权限校验的操作者 ID。
        return actor;
    }

    // 构建目录管理权限不足错误。
    private ApiException denied() {
        // 返回目录管理权限不足对应的统一 API 异常。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current catalog permission is required.");
    }

    // 把数据库或事务故障转换为依赖暂不可用错误。
    private ApiException unavailable() {
        // 返回数据库、事务或依赖暂时不可用对应的统一 API 异常。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Product administration is currently unavailable.");
    }

    // 构建当前目录资源不存在错误。
    private ApiException notFound() {
        // 返回目标资源不存在对应的统一 API 异常。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Product was not found.");
    }

    // 构建版本或唯一性冲突错误。
    private ApiException conflict(String message) {
        // 返回数据版本或唯一性冲突对应的统一 API 异常。
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }

    // 构建违反商品状态流转或上架前置条件的业务规则错误。
    private ApiException ruleViolation(String message) {
        // 返回当前业务状态不允许该操作对应的统一 API 异常。
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }
}
