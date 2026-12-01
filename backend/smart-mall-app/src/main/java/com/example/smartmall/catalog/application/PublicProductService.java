// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入商品完整详情。
import com.example.smartmall.catalog.domain.PublicProductDetail;
// 引入商品分页结果。
import com.example.smartmall.catalog.domain.PublicProductPage;
// 引入商品仓储查询条件。
import com.example.smartmall.catalog.domain.PublicProductQuery;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.PublicProductRepository;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入精确金额和数值处理。
import java.math.BigDecimal;
// 引入不依赖系统语言的大小写规范化。
import java.util.Locale;
// 引入正则表达式规则。
import java.util.regex.Pattern;
// 引入Spring 应用服务注册注解。
import org.springframework.stereotype.Service;
// 引入Spring 事务边界。
import org.springframework.transaction.annotation.Transactional;

// 注册为 Spring 应用服务，负责组合目录业务规则。
@Service
// 处理公开商品列表与详情读取；规范化类目、品牌、价格、排序及分页，只允许公开上架商品入口。
public class PublicProductService {

    // 校验非负价格的十进制格式，最多保留两位小数。
    private static final Pattern PRICE = Pattern.compile("[0-9]{1,10}(\\.[0-9]{1,2})?");
    // 列表默认从第 1 页开始。
    private static final int DEFAULT_PAGE = 1;
    // 默认每页展示 20 条记录。
    private static final int DEFAULT_SIZE = 20;
    // 限制最大页码，避免不受限的分页输入。
    private static final int MAX_PAGE = 10_000;
    // 每页最多读取 100 条记录。
    private static final int MAX_SIZE = 100;

    // 目录数据访问端口。
    private final PublicProductRepository repository;

    // 注入商品处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public PublicProductService(PublicProductRepository repository) {
        // 保存注入的目录数据访问端口。
        this.repository = repository;
    }

    // 使用只读事务，由 Spring 管理提交与回滚。
    @Transactional(readOnly = true)
    // 读取商品管理列表，查询前后均复核实时目录管理权限。
    public PublicProductPage list(PublicProductListCriteria criteria) {
        // 公开目录不支持关键字参数，有关键字时要求使用商品搜索接口。
        if (criteria.q() != null && !criteria.q().isBlank()) {
            // 抛出错误：公开目录列表不接收关键字，关键字由搜索接口处理。
            throw validation("q is only supported by /api/v1/search/products.");
        }
        requireOnSaleOnly(criteria.onSaleOnly());
        // 设置最低价格筛选值：校验可选价格的非负十进制格式，最多两位小数，再转为 BigDecimal。
        BigDecimal minPrice = parsePrice(criteria.minPrice(), "minPrice");
        // 设置最高价格筛选值：校验可选价格的非负十进制格式，最多两位小数，再转为 BigDecimal。
        BigDecimal maxPrice = parsePrice(criteria.maxPrice(), "maxPrice");
        // 价格下限高于上限，拒绝无效筛选区间。
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            // 抛出错误：最低价不能高于最高价。
            throw validation("minPrice cannot be greater than maxPrice.");
        }
        // 设置仓储查询条件：商品仓储查询条件。
        PublicProductQuery query = new PublicProductQuery(
                parseNullableId(criteria.categoryId(), "categoryId"),
                normalizeBrand(criteria.brand()),
                // 传入最低价格筛选值。
                minPrice,
                // 传入最高价格筛选值。
                maxPrice,
                // 按统一显示顺序排序当前类目列表。
                parseSort(criteria.sort()),
                parseBoundedInteger(criteria.page(), "page", DEFAULT_PAGE, MAX_PAGE),
                parseBoundedInteger(criteria.size(), "size", DEFAULT_SIZE, MAX_SIZE));
        // 把解析后的公开目录筛选条件交给仓储，返回对应商品分页。
        return repository.findPage(query);
    }

    // 使用只读事务，由 Spring 管理提交与回滚。
    @Transactional(readOnly = true)
    // 按商品 ID 读取详情，不存在时返回资源不存在错误。
    public PublicProductDetail getDetail(long productId) {
        // 返回从商品管理或公开仓储重新读取商品完整详情。
        return repository.findDetail(productId)
                // 缺少必要数据时抛出指定错误，避免以空值继续执行业务。
                .orElseThrow(() -> new ApiException(
                        ErrorCode.RESOURCE_NOT_FOUND, "Product was not found."));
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

    // 规范化品牌筛选文本，并限制最多 128 个字符。
    private String normalizeBrand(String value) {
        // 未提供输入或输入为空白，使用当前字段的缺省处理。
        if (value == null || value.isBlank()) {
            // 返回空值，表示该可选字段未设置。
            return null;
        }
        // 设置品牌名称或记录：去掉输入文本两端的空白。
        String brand = value.trim();
        // 品牌筛选名称超过 128 个字符，拒绝该输入。
        if (brand.length() > 128) {
            // 抛出错误：品牌筛选文本最多 128 个字符。
            throw validation("brand must contain at most 128 characters.");
        }
        // 返回品牌名称或记录。
        return brand;
    }

    // 校验可选价格的非负十进制格式，最多两位小数，再转为 BigDecimal。
    private BigDecimal parsePrice(String value, String field) {
        // 未提供输入或输入为空白，使用当前字段的缺省处理。
        if (value == null || value.isBlank()) {
            // 返回空值，表示该可选字段未设置。
            return null;
        }
        // 设置规范化后的值：去掉输入文本两端的空白。
        String normalized = value.trim();
        // 价格不是非负十进制文本或小数超过两位，拒绝解析。
        if (!PRICE.matcher(normalized).matches()) {
            // 抛出错误：请求参数不满足格式、范围或必填约束。
            throw validation(field + " must be a non-negative decimal with at most 2 fraction digits.");
        }
        // 返回由十进制文本精确解析的金额或数值。
        return new BigDecimal(normalized);
    }

    // 把公开排序参数转换为受支持的排序枚举。
    private PublicProductQuery.Sort parseSort(String value) {
        // 排序参数缺省时使用 relevance 作为目录默认顺序，其余输入去空白并转小写。
        String normalized = value == null || value.isBlank()
                ? "relevance" : value.trim().toLowerCase(Locale.ROOT);
        // 返回根据受控枚举或属性类型选择对应的处理分支。
        return switch (normalized) {
            // 对默认目录顺序使用对应的规范化、显示或排序规则。
            case "relevance" -> PublicProductQuery.Sort.CATALOG;
            // 对价格升序使用对应的规范化、显示或排序规则。
            case "price_asc" -> PublicProductQuery.Sort.PRICE_ASC;
            // 对价格降序使用对应的规范化、显示或排序规则。
            case "price_desc" -> PublicProductQuery.Sort.PRICE_DESC;
            // 该取值不在受支持范围内，返回具体的参数或业务错误。
            default -> throw validation("sort must be relevance, price_asc, or price_desc.");
        };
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

    // 公开目录只允许查询上架商品，缺省值、true 和 1 均按该约束处理。
    private void requireOnSaleOnly(String value) {
        // 缺省、空白、true 或 1 都表示只看上架商品，直接通过公开目录约束。
        if (value == null || value.isBlank() || "true".equalsIgnoreCase(value.trim())
                || "1".equals(value.trim())) {
            // 当前条件已满足，无需继续处理此方法。
            return;
        }
        // 抛出错误：公开目录只允许查询上架商品。
        throw validation("onSaleOnly can only be true for the public catalog.");
    }

    // 构建参数校验失败错误，并保留具体字段原因。
    private ApiException validation(String message) {
        // 返回输入不满足字段约束对应的统一 API 异常。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
