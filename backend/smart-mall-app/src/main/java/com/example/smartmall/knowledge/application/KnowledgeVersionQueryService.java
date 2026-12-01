// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 KnowledgeVersionPage：封装KnowledgeVersion查询的一页条目、总条数及分页边界。
import com.example.smartmall.knowledge.domain.KnowledgeVersionPage;
// 引入 KnowledgeVersionQuery：承载KnowledgeVersion经校验的筛选条件与有界分页参数。
import com.example.smartmall.knowledge.domain.KnowledgeVersionQuery;
// 引入 KnowledgeVersionRepository：定义KnowledgeVersion的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeVersionRepository;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 Locale：集合、可选值及数据校验。
import java.util.Locale;
// 引入 Set：集合、可选值及数据校验。
import java.util.Set;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 DataAccessException：DataAccessException 提供的类型或方法支持。
import org.springframework.dao.DataAccessException;
// 引入 TransactionException：Spring 事务边界与隔离控制。
import org.springframework.transaction.TransactionException;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;
// 引入 Isolation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Isolation;
// 引入 Propagation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Propagation;

// 注册由 Spring 注入的业务服务。
@Service
// 校验知识源、版本状态及分页边界，查询版本列表后再次核验当前权限。
public class KnowledgeVersionQueryService {

    // 未传页码时从第一页开始。
    private static final int DEFAULT_PAGE = 1;
    // 未传分页大小时使用固定默认条数。
    private static final int DEFAULT_SIZE = 20;
    // 限制最大页码，避免无界偏移查询。
    private static final int MAX_PAGE = 10_000;
    // 限制单页结果数量，避免过量读取或暴露正文。
    private static final int MAX_SIZE = 100;
    // 接口允许的业务状态集合。
    private static final Set<String> STATUSES = Set.of(
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            "UPLOADED", "PARSING", "INDEXING", "ACTIVE", "FAILED", "NEEDS_REVIEW", "DISABLED");

    // 声明或接收 repository：知识内容版本分页查询仓储。
    private final KnowledgeVersionRepository repository;
    // 声明或接收 authorization：知识管理实时权限校验服务。
    private final KnowledgeManagementAuthorization authorization;

    // 构造KnowledgeVersionQueryService，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeVersionQueryService(KnowledgeVersionRepository repository, KnowledgeManagementAuthorization authorization) {
        // 保存构造依赖：知识内容版本分页查询仓储。
        this.repository = repository;
        // 保存构造依赖：知识管理实时权限校验服务。
        this.authorization = authorization;
    }

    // 使用独立短事务读取数据，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 校验必传知识源、可选版本状态和分页参数，查询前后复核当前知识管理权限。
    public KnowledgeVersionPage list(String sourceId, String status, String page, String size) {
        // 建立 query（查询条件）：KnowledgeVersionQuery 数据。
        var query=new KnowledgeVersionQuery(
                // 解析支持范围内的标识，拒绝格式错误或溢出。
                parseId(sourceId),
                // 规范化为大写状态值并核对允许集合。
                parseStatus(status),
                // 未传时使用默认值，已传时要求整数且落在分页边界内。
                parseBoundedInteger(page, "page", DEFAULT_PAGE, MAX_PAGE),
                // 未传时使用默认值，已传时要求整数且落在分页边界内。
                parseBoundedInteger(size, "size", DEFAULT_SIZE, MAX_SIZE));
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 actor（当前操作身份）：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
            var actor=authorization.requireManager();
            // 计算并保存 result（本次处理结果）：根据业务可见性与可选条件查询总数和一页数据。
            var result=repository.findPage(query);
            // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
            authorization.recheck(actor);
            // 返回本次处理结果。
            return result;
        }
        // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
        catch(DataAccessException | TransactionException exception) {
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw KnowledgeManagementAuthorization.unavailable();
        }
    }

    // 解析支持范围内的标识，拒绝格式错误或溢出。
    private long parseId(String value) {
        // 根据待校验值判断是否进入本分支（value == null || value.isBlank())）。
        if (value == null || value.isBlank()) {
            // 请求参数校验失败的错误。
            throw validation("sourceId is required.");
        }
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 id（记录标识）：Long.parseUnsignedLong(value.trim())（待校验值）。
            long id=Long.parseUnsignedLong(value.trim());
            // 条件 id<=0 决定当前分支；条件触发则把格式、符号或数值溢出纳入标识校验失败处理。
            if(id<=0)throw new NumberFormatException();
            // 返回记录标识。
            return id;
        }
        // 把格式错误和数值溢出统一映射为参数校验失败。
        catch (NumberFormatException exception) {
            // 请求参数校验失败的错误。
            throw validation("sourceId must be an unsigned integer within the supported ID range.");
        }
    }

    // 规范化为大写状态值并核对允许集合。
    private String parseStatus(String value) {
        // 根据待校验值判断是否进入本分支（value == null || value.isBlank())）。
        if (value == null || value.isBlank()) {
            // 返回空值表示没有可确认的目标或提交结果，调用方必须按缺失分支处理。
            return null;
        }
        // 计算并保存 normalized（规范化后的值）：value.trim().toUpperCase(Locale.ROOT)（待校验值）。
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        // 根据规范化后的值判断是否进入本分支（!STATUSES.contains(normalized))）。
        if (!STATUSES.contains(normalized)) {
            // 请求参数校验失败的错误。
            throw validation("status must be a valid knowledge version status.");
        }
        // 返回规范化后的值。
        return normalized;
    }

    // 未传时使用默认值，已传时要求整数且落在分页边界内。
    private int parseBoundedInteger(String value, String field, int defaultValue, int maximum) {
        // 根据待校验值判断是否进入本分支（value == null || value.isBlank())）。
        if (value == null || value.isBlank()) {
            // 返回未传参数时的默认值。
            return defaultValue;
        }
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 number（解析后的整数）：Integer.parseInt(value.trim())（待校验值）。
            int number = Integer.parseInt(value.trim());
            // 根据允许上限判断是否进入本分支（number < 1 || number > maximum)）。
            if (number < 1 || number > maximum) {
                // 把格式、符号或数值溢出纳入标识校验失败处理。
                throw new NumberFormatException();
            }
            // 返回解析后的整数。
            return number;
        }
        // 把格式错误和数值溢出统一映射为参数校验失败。
        catch (NumberFormatException exception) {
            // 请求参数校验失败的错误。
            throw validation(field + " must be an integer between 1 and " + maximum + ".");
        }
    }

    // 构造请求参数校验失败的错误。
    private ApiException validation(String message) {
        // 参数格式或边界不符合接口约定。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
