// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入商品完整详情。
import com.example.smartmall.catalog.domain.ManagedProductDetail;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
// 引入商品主键分配端口。
import com.example.smartmall.catalog.domain.ProductIdGenerator;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductWriteRepository;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductStatusRepository;
// 引入商品索引事件及聚合版本。
import com.example.smartmall.catalog.domain.ProductStatusRepository.ProductOutboxEvent;
// 引入目录数据主键分配端口。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入可注入时钟，便于保持时间来源一致。
import java.time.Clock;
// 引入数据库使用的日期时间值。
import java.time.LocalDateTime;
// 引入UTC 时区转换。
import java.time.ZoneOffset;
// 引入键值映射。
import java.util.Map;
// 引入统一处理数据库访问故障。
import org.springframework.dao.DataAccessException;
// 引入商品数据库记录。
import com.example.smartmall.catalog.domain.ProductWriteRepository.ProductRecord;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入读取当前认证身份和角色。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入JSON 编解码失败处理。
import com.fasterxml.jackson.core.JsonProcessingException;
// 引入JSON 字段类型及显式 null 检查。
import com.fasterxml.jackson.databind.JsonNode;
// 引入JSON 编解码。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入可扩展列表。
import java.util.ArrayList;
// 引入无序去重集合。
import java.util.HashSet;
// 引入有序列表。
import java.util.List;
// 引入不依赖系统语言的大小写规范化。
import java.util.Locale;
// 引入去重集合。
import java.util.Set;
// 引入正则表达式规则。
import java.util.regex.Pattern;
// 引入将数据库唯一键冲突转换为业务冲突。
import org.springframework.dao.DuplicateKeyException;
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
// 维护商品主体的创建与部分更新：校验目录引用和编辑权限，使用版本检查防止覆盖并发修改，上架商品更新时写入索引事件。
public class ProductWriteService {

    // 限制商品编号为字母、数字、下划线或连字符，长度不超过 32。
    private static final Pattern PRODUCT_NO = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,31}");
    // 单个商品最多允许 20 条卖点。
    private static final int MAX_SELLING_POINTS = 20;

    // 目录数据访问端口。
    private final ProductWriteRepository repository;
    // 商品管理详情与实时权限读取端口。
    private final ProductAdministrationRepository administrationRepository;
    // 业务标识生成器。
    private final ProductIdGenerator idGenerator;
    // JSON 序列化与解析工具。
    private final ObjectMapper objectMapper;
    // 商品索引事件写入端口。
    private final ProductStatusRepository events;
    // 事件追踪标识生成器。
    private final TraceIdGenerator traces;
    // 可注入的时间来源。
    private final Clock clock;
    // 当前登录身份提供器。
    private final CurrentPrincipalProvider principals;

    // 注入商品处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public ProductWriteService(
            // 目录数据访问端口。
            ProductWriteRepository repository,
            // 商品管理详情与实时权限读取端口。
            ProductAdministrationRepository administrationRepository,
            // 业务标识生成器。
            ProductIdGenerator idGenerator,
            // JSON 序列化与解析工具。
            ObjectMapper objectMapper,
            // 商品索引事件写入端口。
            ProductStatusRepository events,TraceIdGenerator traces,Clock clock,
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
        // 保存注入的商品索引事件写入端口、事件追踪标识生成器、可注入的时间来源。
        this.events=events;this.traces=traces;this.clock=clock;
        // 保存注入的当前登录身份提供器。
        this.principals = principals;
    }

    // 使用写事务，每次开启独立事务，读取已提交数据，超时 10 秒，由 Spring 管理提交与回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 校验商品创建输入与当前权限，写入数据后重新读取完整管理结果。
    public ManagedProductDetail create(CreateProductCommand command) {
        // 设置商品编号：统一商品编号为大写，并检查字符与长度约束。
        String productNo = normalizeProductNo(command.productNo());
        // 设置商品标题：规范化必填文本，并检查非空和字段长度上限。
        String title = normalizeRequired(command.title(), 200, "title");
        // 设置商品副标题：规范化可选文本；空白结果转为 null，非空内容检查长度上限。
        String subtitle = normalizeOptional(command.subtitle(), 255, "subtitle");
        // 设置商品卖点：逐条去空白并校验卖点非空、唯一性及数量，再编码为 JSON 数组。
        String sellingPoints = encodeSellingPoints(command.sellingPoints());
        // 设置商品详情：复用可选文本校验，并拒绝包含尖括号的内容，当前仅接受纯文本。
        String detail = normalizePlainText(command.description(), 200_000, "description");
        // 设置服务说明：复用可选文本校验，并拒绝包含尖括号的内容，当前仅接受纯文本。
        String policy = normalizePlainText(command.servicePolicy(), 10_000, "servicePolicy");
        // 在事务内检查当前权限并完成商品读写，统一处理持久化故障。
        try {
            // 设置已通过权限校验的操作者 ID：重新核验登录身份与实时 catalog:manage 权限后得到的操作者 ID。
            long actor = authorize();
            // 命令中的操作者与当前登录用户不一致，拒绝代他人操作。
            if (actor != command.actorUserId()) {
                // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
                throw denied();
            }
            // 设置类目 ID：要求引用的类目 ID 为正且存在，缺失时复核权限后报错。
            long categoryId = requireExistingCategory(command.categoryId(), actor);
            // 设置品牌 ID：允许不指定品牌；提供品牌时要求正 ID 且引用存在。
            Long brandId = optionalExistingBrand(command.brandId(), actor);
            // 设置记录标识：为本次新资源或事件生成唯一标识。
            long id = idGenerator.nextId();
            // 商品编号已存在，复核权限后报告唯一性冲突。
            if (repository.existsProductNo(productNo, id)) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：商品编号已存在。
                throw conflict("Product number already exists.");
            }
            // 在事务内检查当前权限并完成商品读写，统一处理持久化故障。
            try {
                // 将已校验的商品字段写入数据库。
                repository.insert(id, productNo, categoryId, brandId, title, subtitle,
                        // 向当前命令、记录或响应传入命令中的操作者 ID。
                        sellingPoints, detail, policy, command.actorUserId());
            // 捕获数据库唯一键冲突，转换为目录业务冲突；事务随异常回滚。
            } catch (DuplicateKeyException exception) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：商品编号已存在。
                throw conflict("Product number already exists.");
            }
            // 设置创建后重新读取的完整记录：重新读取写入后的商品完整详情，缺失时抛出资源不存在错误。
            var created = requireDetail(id, actor);
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
            // 返回创建后重新读取的完整记录。
            return created;
        // 将数据库或事务故障统一转换为依赖暂不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 抛出错误：数据库或事务依赖暂时不可用。
            throw unavailable();
        }
    }

    // 使用写事务，每次开启独立事务，读取已提交数据，超时 10 秒，由 Spring 管理提交与回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 校验当前权限、商品状态与期望版本，按请求语义更新字段并回读结果。
    public ManagedProductDetail update(long id, UpdateProductCommand command) {
        // 标题缺省时保留原值；请求提供标题时按必填及最大长度规则校验。
        String parsedTitle = command.title() == null
                ? null : normalizeRequired(command.title(), 200, "title");
        // 设置请求中新提供的副标题：应用层写入命令的请求是否显式提供了副标题字段。
        String parsedSubtitle = command.subtitleSpecified()
                ? normalizeOptional(command.subtitle(), 255, "subtitle") : null;
        // 设置请求中新提供的卖点 JSON：应用层写入命令的请求是否显式提供了卖点字段。
        String parsedSellingPoints = command.sellingPointsSpecified()
                ? encodeSellingPoints(command.sellingPoints()) : null;
        // 设置请求中新提供的详情文本：应用层写入命令的是否显式提供描述字段。
        String parsedDetail = command.descriptionSpecified()
                ? normalizePlainText(command.description(), 200_000, "description") : null;
        // 设置请求中新提供的服务说明：应用层写入命令的请求是否显式提供了服务说明字段。
        String parsedPolicy = command.servicePolicySpecified()
                ? normalizePlainText(command.servicePolicy(), 10_000, "servicePolicy") : null;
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
            ProductRecord current = repository.findForUpdate(id).orElse(null);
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
            // 设置类目 ID：当前已读取的记录的类目 ID。
            long categoryId = current.categoryId();
            // 请求提供新类目，重新校验该引用存在。
            if (command.categoryId() != null) {
                // 设置类目 ID：要求引用的类目 ID 为正且存在，缺失时复核权限后报错。
                categoryId = requireExistingCategory(command.categoryId(), actor);
            }
            // 设置品牌 ID：当前已读取的记录的品牌 ID。
            Long brandId = current.brandId();
            // 品牌字段被显式提供，允许替换或清空当前品牌。
            if (command.brandIdSpecified()) {
                // 设置品牌 ID：允许不指定品牌；提供品牌时要求正 ID 且引用存在。
                brandId = optionalExistingBrand(command.brandId(), actor);
            }
            // 设置商品标题：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
            String title = parsedTitle == null ? current.title() : parsedTitle;
            // 向当前命令、记录或响应传入请求是否显式提供了副标题字段、商品副标题。
            String subtitle = command.subtitleSpecified() ? parsedSubtitle : current.subtitle();
            // 设置商品卖点：应用层写入命令的请求是否显式提供了卖点字段。
            String sellingPoints = command.sellingPointsSpecified()
                    ? parsedSellingPoints : current.sellingPoints();
            // 向当前命令、记录或响应传入是否显式提供描述字段、商品详情存储文本。
            String detail = command.descriptionSpecified() ? parsedDetail : current.detailHtml();
            // 向当前命令、记录或响应传入请求是否显式提供了服务说明字段、售后服务说明。
            String policy = command.servicePolicySpecified() ? parsedPolicy : current.servicePolicy();
            // 在事务内检查当前权限并完成商品读写，统一处理持久化故障。
            try {
                // 使用 ID 与期望版本执行条件更新；没有修改成功时按并发版本冲突处理。
                if (!repository.update(id, categoryId, brandId, title, subtitle, sellingPoints,
                        // 补齐条件更新的字段与版本参数，失败分支按当前资源或版本冲突处理。
                        detail, policy, command.expectedVersion(), command.actorUserId())) {
                    // 抛出错误：商品版本已被其他请求修改。
                    throw conflict("Product was changed by another request.");
                }
            // 捕获数据库唯一键冲突，转换为目录业务冲突；事务随异常回滚。
            } catch (DuplicateKeyException exception) {
                // 抛出错误：商品编号已存在。
                throw conflict("Product number already exists.");
            }
            // 当前商品已上架，主体更新后需要排队刷新搜索索引。
            if ("ON_SALE".equals(current.status())) {
                // 在事务内检查当前权限并完成商品读写，统一处理持久化故障。
                try {
                    // 设置变更后的商品版本：商品当前版本加一，作为本次索引事件和审计的目标版本。
                    long nextVersion=current.version()+1;
                    // 把商品版本与目标索引状态写入 Outbox，由异步任务同步搜索索引。
                    events.appendOutbox(new ProductOutboxEvent(traces.next(),id,nextVersion,"PRODUCT_UPSERT",
                            objectMapper.writeValueAsString(Map.of("productId",Long.toString(id),"status","ON_SALE","targetVersion",nextVersion)),
                            LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC)));
                // 将数据库或事务故障统一转换为依赖暂不可用错误。
                } catch (DataAccessException | JsonProcessingException failure) {
                    // 抛出错误：数据库、事务或依赖暂时不可用。
                    throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product update could not be queued for indexing.");
                }
            }
            // 设置更新后重新读取的完整记录：重新读取写入后的商品完整详情，缺失时抛出资源不存在错误。
            var updated = requireDetail(id, actor);
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
            // 返回更新后重新读取的完整记录。
            return updated;
        // 将数据库或事务故障统一转换为依赖暂不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 抛出错误：数据库或事务依赖暂时不可用。
            throw unavailable();
        }
    }

    // 重新读取写入后的商品完整详情，缺失时抛出资源不存在错误。
    private ManagedProductDetail requireDetail(long id, long actor) {
        // 设置商品详情：从商品管理或公开仓储重新读取商品完整详情。
        var detail = administrationRepository.findDetail(id).orElse(null);
        // 写入后无法重新读取商品详情，先复核权限再返回错误。
        if (detail == null) {
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
            // 抛出错误：目标目录资源不存在。
            throw notFound();
        }
        // 返回商品详情。
        return detail;
    }

    // 要求引用的类目 ID 为正且存在，缺失时复核权限后报错。
    private long requireExistingCategory(Long value, long actor) {
        // 未提供正类目 ID 或引用类目不存在，拒绝商品写入。
        if (value == null || value <= 0 || !repository.categoryExists(value)) {
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
            // 抛出错误：引用类目不存在。
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Category was not found.");
        }
        // 返回待处理的值。
        return value;
    }

    // 允许不指定品牌；提供品牌时要求正 ID 且引用存在。
    private Long optionalExistingBrand(Long value, long actor) {
        // 未提供可选值，按当前字段的空值规则处理。
        if (value == null) {
            // 返回空值，表示该可选字段未设置。
            return null;
        }
        // 品牌 ID 非正或引用品牌不存在，拒绝商品写入。
        if (value <= 0 || !repository.brandExists(value)) {
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
            // 抛出错误：引用品牌不存在。
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Brand was not found.");
        }
        // 返回待处理的值。
        return value;
    }

    // 检查商品引用的类目存在。
    private long requireCategory(Long value) {
        // 未提供正类目 ID 或引用类目不存在，拒绝商品写入。
        if (value == null || value <= 0 || !repository.categoryExists(value)) {
            // 抛出错误：引用类目不存在。
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Category was not found.");
        }
        // 返回待处理的值。
        return value;
    }

    // 允许没有品牌；提供品牌时校验引用存在。
    private Long optionalBrand(Long value) {
        // 未提供可选值，按当前字段的空值规则处理。
        if (value == null) {
            // 返回空值，表示该可选字段未设置。
            return null;
        }
        // 品牌 ID 非正或引用品牌不存在，拒绝商品写入。
        if (value <= 0 || !repository.brandExists(value)) {
            // 抛出错误：引用品牌不存在。
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Brand was not found.");
        }
        // 返回待处理的值。
        return value;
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

    // 统一商品编号为大写，并检查字符与长度约束。
    private String normalizeProductNo(String value) {
        // 设置商品编号：去掉两端空白并按固定区域规则统一为大写。
        String productNo = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        // 商品编号格式或长度不符合当前约束，拒绝保存。
        if (!PRODUCT_NO.matcher(productNo).matches()) {
            // 抛出错误：请求参数不满足格式、范围或必填约束。
            throw validation("productNo must match [A-Z0-9][A-Z0-9_-]{0,31}.");
        }
        // 返回商品编号。
        return productNo;
    }

    // 规范化必填文本，并检查非空和字段长度上限。
    private String normalizeRequired(String value, int max, String field) {
        // 设置规范化后的值：去掉两端空白的输入文本；未提供时使用空字符串。
        String normalized = value == null ? "" : value.trim();
        // 必填文本去空白后为空或超过此字段最大长度。
        if (normalized.isEmpty() || normalized.length() > max) {
            // 抛出错误：请求参数不满足格式、范围或必填约束。
            throw validation(field + " must contain 1 to " + max + " characters.");
        }
        // 返回规范化后的值。
        return normalized;
    }

    // 规范化可选文本；空白结果转为 null，非空内容检查长度上限。
    private String normalizeOptional(String value, int max, String field) {
        // 未提供可选值，按当前字段的空值规则处理。
        if (value == null) {
            // 返回空值，表示该可选字段未设置。
            return null;
        }
        // 设置规范化后的值：去掉输入文本两端的空白。
        String normalized = value.trim();
        // 可选文本超过此字段允许的最大长度。
        if (normalized.length() > max) {
            // 抛出错误：请求参数不满足格式、范围或必填约束。
            throw validation(field + " must not exceed " + max + " characters.");
        }
        // 返回规范化非空文本，空白文本统一为 null。
        return normalized.isEmpty() ? null : normalized;
    }

    // 复用可选文本校验，并拒绝包含尖括号的内容，当前仅接受纯文本。
    private String normalizePlainText(String value, int max, String field) {
        // 设置规范化后的值：规范化可选文本；空白结果转为 null，非空内容检查长度上限。
        String normalized = normalizeOptional(value, max, field);
        // 文本包含尖括号，当前详情或服务说明只接受纯文本，拒绝 HTML 风格内容。
        if (normalized != null && (normalized.indexOf('<') >= 0 || normalized.indexOf('>') >= 0)) {
            // 抛出错误：请求参数不满足格式、范围或必填约束。
            throw validation(field + " currently accepts plain text only.");
        }
        // 返回规范化后的值。
        return normalized;
    }

    // 逐条去空白并校验卖点非空、唯一性及数量，再编码为 JSON 数组。
    private String encodeSellingPoints(List<String> values) {
        // 设置规范化后的值：可按顺序追加的列表。
        List<String> normalized = new ArrayList<>();
        // 设置用于检查重复值的集合：用于去重的集合。
        Set<String> unique = new HashSet<>();
        // 逐项处理待处理的值，完成集合中每个元素的校验或结果组装。
        for (String value : values == null ? List.<String>of() : values) {
            // 设置当前规范化后的卖点：去掉两端空白的输入文本；未提供时使用空字符串。
            String point = value == null ? "" : value.trim();
            // 卖点去空白后为空，拒绝空白卖点。
            if (point.isEmpty()) {
                // 抛出错误：商品卖点不能包含空白项。
                throw validation("sellingPoints cannot contain blank values.");
            }
            // 单条卖点超过 200 个字符或与已有卖点重复。
            if (point.length() > 200 || !unique.add(point)) {
                // 抛出错误：每条卖点不能重复且最多 200 个字符。
                throw validation("sellingPoints must be unique and contain at most 200 characters each.");
            }
            // 向当前命令、记录或响应传入add。
            normalized.add(point);
        }
        // 规范化后的卖点超过 20 条，拒绝保存。
        if (normalized.size() > MAX_SELLING_POINTS) {
            // 抛出错误：商品卖点最多 20 条。
            throw validation("sellingPoints cannot contain more than 20 values.");
        }
        // 执行可能失败的解析、读取或编码，并在异常分支保持明确的失败语义。
        try {
            // 返回将当前结构编码成 JSON 字符串。
            return objectMapper.writeValueAsString(normalized);
        // JSON 编解码失败不能产生完整目录数据，按内部错误终止。
        } catch (JsonProcessingException exception) {
            // 抛出错误：数据编码或内部处理失败。
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "sellingPoints could not be encoded.");
        }
    }

    // 构建当前目录资源不存在错误。
    private ApiException notFound() {
        // 返回目标资源不存在对应的统一 API 异常。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Product was not found.");
    }

    // 构建参数校验失败错误，并保留具体字段原因。
    private ApiException validation(String message) {
        // 返回输入不满足字段约束对应的统一 API 异常。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }

    // 构建版本或唯一性冲突错误。
    private ApiException conflict(String message) {
        // 返回数据版本或唯一性冲突对应的统一 API 异常。
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
