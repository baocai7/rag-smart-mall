// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入商品分页结果。
import com.example.smartmall.catalog.domain.ManagedProductPage;
// 引入商品完整详情。
import com.example.smartmall.catalog.domain.ManagedProductDetail;
// 引入商品仓储查询条件。
import com.example.smartmall.catalog.domain.ManagedProductQuery;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入读取当前认证身份和角色。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入不依赖系统语言的大小写规范化。
import java.util.Locale;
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
// 管理端商品查询服务：解析筛选条件，在查询前后检查当前用户的实时目录管理权限。
public class ProductAdministrationService {

    // 列表默认从第 1 页开始。
    private static final int DEFAULT_PAGE = 1;
    // 默认每页展示 20 条记录。
    private static final int DEFAULT_SIZE = 20;
    // 限制最大页码，避免不受限的分页输入。
    private static final int MAX_PAGE = 10_000;
    // 每页最多读取 100 条记录。
    private static final int MAX_SIZE = 100;

    // 目录数据访问端口。
    private final ProductAdministrationRepository repository;
    // 当前登录身份提供器。
    private final CurrentPrincipalProvider principals;

    // 注入商品处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public ProductAdministrationService(ProductAdministrationRepository repository,
            // 当前登录身份提供器。
            CurrentPrincipalProvider principals) {
        // 保存注入的目录数据访问端口。
        this.repository = repository;
        // 保存注入的当前登录身份提供器。
        this.principals = principals;
    }

    // 使用只读事务，每次开启独立事务，读取已提交数据，超时 5 秒，由 Spring 管理提交与回滚。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 读取商品管理列表，查询前后均复核实时目录管理权限。
    public ManagedProductPage list(AdminProductListCriteria criteria) {
        // 设置仓储查询条件：商品仓储查询条件。
        ManagedProductQuery query = new ManagedProductQuery(
                normalizeKeyword(criteria.q()),
                parseNullableId(criteria.categoryId(), "categoryId"),
                parseStatus(criteria.status()),
                parseBoundedInteger(criteria.page(), "page", DEFAULT_PAGE, MAX_PAGE),
                parseBoundedInteger(criteria.size(), "size", DEFAULT_SIZE, MAX_SIZE));
        // 执行可能失败的解析、读取或编码，并在异常分支保持明确的失败语义。
        try {
            // 设置已通过权限校验的操作者 ID：重新核验登录身份与实时 catalog:manage 权限后得到的操作者 ID。
            long actor = authorize();
            // 按规范化关键字、类目、状态与分页条件读取管理端商品页。
            var result = repository.findPage(query);
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
            // 返回已重新核验当前权限的商品查询结果。
            return result;
        // 将数据库或事务故障统一转换为依赖暂不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 抛出错误：数据库或事务依赖暂时不可用。
            throw unavailable();
        }
    }

    // 使用只读事务，每次开启独立事务，读取已提交数据，超时 5 秒，由 Spring 管理提交与回滚。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 按商品 ID 读取详情，不存在时返回资源不存在错误。
    public ManagedProductDetail getDetail(long productId) {
        // 执行可能失败的解析、读取或编码，并在异常分支保持明确的失败语义。
        try {
            // 设置已通过权限校验的操作者 ID：重新核验登录身份与实时 catalog:manage 权限后得到的操作者 ID。
            long actor = authorize();
            // 设置商品详情：从商品管理或公开仓储重新读取商品完整详情。
            var detail = repository.findDetail(productId);
            // 指定商品未返回详情，复核权限后报告资源不存在。
            if (detail.isEmpty()) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：商品不存在或不符合当前读取条件。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Product was not found.");
            }
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
            // 权限已再次通过，取出已确认存在的商品详情返回。
            return detail.get();
        // 将数据库或事务故障统一转换为依赖暂不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 抛出错误：数据库或事务依赖暂时不可用。
            throw unavailable();
        }
    }

    // 去掉关键字两端空白，并限制最多 200 个字符。
    private String normalizeKeyword(String value) {
        // 未提供输入或输入为空白，使用当前字段的缺省处理。
        if (value == null || value.isBlank()) {
            // 返回空值，表示该可选字段未设置。
            return null;
        }
        // 设置管理端关键字：去掉输入文本两端的空白。
        String keyword = value.trim();
        // 关键字超过 200 个字符，拒绝无界输入。
        if (keyword.length() > 200) {
            // 抛出错误：管理端关键字最多 200 个字符。
            throw validation("q must contain at most 200 characters.");
        }
        // 返回管理端关键字。
        return keyword;
    }

    // 将可选的 ID 文本转换为支持范围内的非负 long；空输入表示没有筛选条件或引用。
    private Long parseNullableId(String value, String field) {
        // 未提供输入或输入为空白，使用当前字段的缺省处理。
        if (value == null || value.isBlank()) {
            // 返回空值，表示该可选字段未设置。
            return null;
        }
        // 尝试解析数字，格式或范围异常交由后续分支转换成参数错误。
        try {
            // 设置记录标识：把 ID 或分页文本解析为整数，并保留溢出检查。
            long id = Long.parseUnsignedLong(value.trim());
            // 无符号 ID 超出当前支持的正 long 范围，拒绝该参数。
            if (id < 0) {
                // 抛出错误：数值格式或范围非法，交由外层统一转换为参数错误。
                throw new NumberFormatException();
            }
            // 返回记录标识。
            return id;
        // 把整数、金额的格式或精度问题转换为参数校验错误。
        } catch (NumberFormatException exception) {
            // 抛出错误：请求参数不满足格式、范围或必填约束。
            throw validation(field + " must be an unsigned integer within the supported ID range.");
        }
    }

    // 解析可选商品状态，统一大小写并拒绝不受支持的状态。
    private ManagedProductQuery.Status parseStatus(String value) {
        // 未提供输入或输入为空白，使用当前字段的缺省处理。
        if (value == null || value.isBlank()) {
            // 返回空值，表示该可选字段未设置。
            return null;
        }
        // 执行可能失败的解析、读取或编码，并在异常分支保持明确的失败语义。
        try {
            // 返回去掉两端空白并按固定区域规则统一为大写。
            return ManagedProductQuery.Status.valueOf(value.trim().toUpperCase(Locale.ROOT));
        // 捕获此处解析或内部处理异常，并按当前操作约定返回错误。
        } catch (IllegalArgumentException exception) {
            // 抛出错误：请求参数不满足格式、范围或必填约束。
            throw validation("status must be DRAFT, PENDING_REVIEW, ON_SALE, or OFF_SALE.");
        }
    }

    // 解析分页整数，空输入使用默认值，并检查 1 到配置上限的范围。
    private int parseBoundedInteger(String value, String field, int defaultValue, int maximum) {
        // 未提供输入或输入为空白，使用当前字段的缺省处理。
        if (value == null || value.isBlank()) {
            // 返回未提供输入时的默认值。
            return defaultValue;
        }
        // 尝试解析数字，格式或范围异常交由后续分支转换成参数错误。
        try {
            // 设置解析后的数值：把 ID 或分页文本解析为整数，并保留溢出检查。
            int number = Integer.parseInt(value.trim());
            // 分页值不在 1 到当前上限之间，按参数错误处理。
            if (number < 1 || number > maximum) {
                // 抛出错误：数值格式或范围非法，交由外层统一转换为参数错误。
                throw new NumberFormatException();
            }
            // 返回解析后的数值。
            return number;
        // 把整数、金额的格式或精度问题转换为参数校验错误。
        } catch (NumberFormatException exception) {
            // 抛出错误：请求参数不满足格式、范围或必填约束。
            throw validation(field + " must be an integer between 1 and " + maximum + ".");
        }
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
        if (!repository.mayManage(actor)) {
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

    // 构建参数校验失败错误，并保留具体字段原因。
    private ApiException validation(String message) {
        // 返回输入不满足字段约束对应的统一 API 异常。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
