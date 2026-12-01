// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 KnowledgeSourcePage：封装KnowledgeSource查询的一页条目、总条数及分页边界。
import com.example.smartmall.knowledge.domain.KnowledgeSourcePage;
// 引入 KnowledgeSourceDetailRepository：定义KnowledgeSourceDetail的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeSourceDetailRepository;
// 引入 KnowledgeSourceQuery：承载KnowledgeSource经校验的筛选条件与有界分页参数。
import com.example.smartmall.knowledge.domain.KnowledgeSourceQuery;
// 引入 KnowledgeSourceRepository：定义KnowledgeSource的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeSourceRepository;
// 引入 KnowledgeSourceSummary：知识源基础信息、乐观锁版本和内容版本统计。
import com.example.smartmall.knowledge.domain.KnowledgeSourceSummary;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 Locale：集合、可选值及数据校验。
import java.util.Locale;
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
// 校验知识源筛选和分页条件，在查询前后核验当前知识管理权限。
public class KnowledgeSourceQueryService {

    // 未传页码时从第一页开始。
    private static final int DEFAULT_PAGE = 1;
    // 未传分页大小时使用固定默认条数。
    private static final int DEFAULT_SIZE = 20;
    // 限制最大页码，避免无界偏移查询。
    private static final int MAX_PAGE = 10_000;
    // 限制单页结果数量，避免过量读取或暴露正文。
    private static final int MAX_SIZE = 100;

    // 声明或接收 repository：知识源摘要分页查询仓储。
    private final KnowledgeSourceRepository repository;
    // 声明或接收 detailRepository：知识源详情查询仓储。
    private final KnowledgeSourceDetailRepository detailRepository;
    // 声明或接收 authorization：知识管理实时权限校验服务。
    private final KnowledgeManagementAuthorization authorization;

    // 构造KnowledgeSourceQueryService，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeSourceQueryService(KnowledgeSourceRepository repository,
            // 声明或接收 detailRepository：知识源详情查询仓储；authorization：知识管理实时权限校验服务。
            KnowledgeSourceDetailRepository detailRepository, KnowledgeManagementAuthorization authorization) {
        // 保存构造依赖：知识源摘要分页查询仓储。
        this.repository = repository;
        // 保存构造依赖：知识源详情查询仓储。
        this.detailRepository = detailRepository;
        // 保存构造依赖：知识管理实时权限校验服务。
        this.authorization = authorization;
    }

    // 使用独立短事务读取数据，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 读取权限范围内的一条业务详情。
    public KnowledgeSourceSummary detail(String sourceId) {
        // 计算并保存 id（记录标识）：parseRequiredId(sourceId, "sourceId")（知识源标识）。
        long id = parseRequiredId(sourceId, "sourceId");
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 actor（当前操作身份）：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
            var actor=authorization.requireManager();
            // 计算并保存 source（来源数据）：读取未删除知识源及历史版本数量和生效版本摘要。
            KnowledgeSourceSummary source = detailRepository.findById(id);
            // 根据来源数据判断是否进入本分支（source == null)）。
            if (source == null) {
                // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                authorization.recheck(actor);
                // 授权范围内未找到目标。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge source was not found.");
            }
            // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
            authorization.recheck(actor);
            // 返回来源数据。
            return source;
        }
        // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
        catch(DataAccessException | TransactionException exception) {
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw KnowledgeManagementAuthorization.unavailable();
        }
    }

    // 使用独立短事务读取数据，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 校验可选商品、状态和分页边界，查询前后检查当前知识管理权限。
    public KnowledgeSourcePage list(String productId, String status, String page, String size) {
        // 建立 query（查询条件）：KnowledgeSourceQuery 数据。
        var query=new KnowledgeSourceQuery(
                // 未传筛选值时返回空，其余值必须是支持范围内的正标识。
                parseNullableId(productId, "productId"),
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

    // 在可选标识解析基础上额外拒绝缺失值。
    private long parseRequiredId(String value, String field) {
        // 计算并保存 id（记录标识）：parseNullableId(value, field)（待校验值、正在校验的请求字段名）。
        Long id = parseNullableId(value, field);
        // 条件 id == null 决定当前分支；条件触发则请求参数校验失败的错误。
        if (id == null) throw validation(field + " must be a positive integer within the supported ID range.");
        // 返回记录标识。
        return id;
    }
    // 未传筛选值时返回空，其余值必须是支持范围内的正标识。
    private Long parseNullableId(String value, String field) {
        // 根据待校验值判断是否进入本分支（value == null || value.isBlank())）。
        if (value == null || value.isBlank()) {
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
            // 请求参数校验失败的错误。
            throw validation(field + " must be an unsigned integer within the supported ID range.");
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
        // 根据规范化后的值判断是否进入本分支（!normalized.equals("ENABLED") && !normalized.equals("DISABLED"))）。
        if (!normalized.equals("ENABLED") && !normalized.equals("DISABLED")) {
            // 请求参数校验失败的错误。
            throw validation("status must be ENABLED or DISABLED.");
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
