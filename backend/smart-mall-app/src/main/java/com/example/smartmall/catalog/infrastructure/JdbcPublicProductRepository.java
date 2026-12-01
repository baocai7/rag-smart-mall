// 商品目录模块的数据库与缓存实现包。
package com.example.smartmall.catalog.infrastructure;

// 引入商品完整详情。
import com.example.smartmall.catalog.domain.PublicProductDetail;
// 引入公开商品属性名称与展示值。
import com.example.smartmall.catalog.domain.PublicProductDetail.PublicProductAttribute;
// 引入公开 SKU 的价格、库存提示和规格。
import com.example.smartmall.catalog.domain.PublicProductDetail.PublicProductSku;
// 引入公开规格轴名称与可选值。
import com.example.smartmall.catalog.domain.PublicProductDetail.PublicProductSpecAxis;
// 引入商品分页结果。
import com.example.smartmall.catalog.domain.PublicProductPage;
// 引入商品仓储查询条件。
import com.example.smartmall.catalog.domain.PublicProductQuery;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.PublicProductRepository;
// 引入商品摘要。
import com.example.smartmall.catalog.domain.PublicProductSummary;
// 引入JSON 字段类型及显式 null 检查。
import com.fasterxml.jackson.databind.JsonNode;
// 引入JSON 编解码。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入精确金额和数值处理。
import java.math.BigDecimal;
// 引入读取 SQL 查询结果列。
import java.sql.ResultSet;
// 引入数据库结果行读取失败声明。
import java.sql.SQLException;
// 引入可扩展列表。
import java.util.ArrayList;
// 引入集合复制、包装与占位符辅助。
import java.util.Collections;
// 引入保持插入顺序的映射。
import java.util.LinkedHashMap;
// 引入保持插入顺序的去重集合。
import java.util.LinkedHashSet;
// 引入有序列表。
import java.util.List;
// 引入键值映射。
import java.util.Map;
// 引入显式表达可能不存在的结果。
import java.util.Optional;
// 引入参数化 JDBC 查询和写入。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入逐行汇总 SKU 规格数据。
import org.springframework.jdbc.core.RowCallbackHandler;
// 引入Spring 仓储组件注册注解。
import org.springframework.stereotype.Repository;

// 注册为 Spring 仓储组件，承接目录持久化访问。
@Repository
// 通过 JDBC 读取公开上架商品与启用 SKU，组装图片、属性和规格轴；导购回查将预算、规格和库存约束作用于同一个 SKU。
public class JdbcPublicProductRepository implements PublicProductRepository {

    // 不需要价格筛选或排序时，用存在性检查确认商品具有有效 SKU，减少聚合成本。
    private static final String PUBLIC_LIST_ELIGIBLE_FROM = """
            FROM mall_product p
            JOIN mall_category c
              ON c.id = p.category_id
             AND c.status = 'ENABLED'
             AND c.deleted_at IS NULL
            LEFT JOIN mall_brand b ON b.id = p.brand_id
            WHERE p.status = 'ON_SALE'
              AND p.deleted_at IS NULL
              AND EXISTS (
                SELECT 1 FROM mall_sku enabled_sku
                WHERE enabled_sku.product_id = p.id
                  AND enabled_sku.status = 'ENABLED' AND enabled_sku.deleted_at IS NULL
              )
            """;

    // 公开列表仅保留启用类目中的上架商品，关联启用且未删除 SKU 的最低售价。
    private static final String PUBLIC_LIST_FROM = """
            FROM mall_product p
            JOIN mall_category c
              ON c.id = p.category_id
             AND c.status = 'ENABLED'
             AND c.deleted_at IS NULL
            LEFT JOIN mall_brand b ON b.id = p.brand_id
            JOIN (
              SELECT product_id, MIN(sale_price) AS min_price
              FROM mall_sku
              WHERE status = 'ENABLED' AND deleted_at IS NULL
              GROUP BY product_id
            ) sku_price ON sku_price.product_id = p.id
            WHERE p.status = 'ON_SALE'
              AND p.deleted_at IS NULL
            """;

    // 带参数绑定的 JDBC 执行器。
    private final JdbcTemplate jdbcTemplate;
    // JSON 序列化与解析工具。
    private final ObjectMapper objectMapper;

    // 注入商品处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public JdbcPublicProductRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        // 保存注入的带参数绑定的 JDBC 执行器。
        this.jdbcTemplate = jdbcTemplate;
        // 保存注入的JSON 序列化与解析工具。
        this.objectMapper = objectMapper;
    }

    // 实现接口约定的目录操作。
    @Override
    // 按筛选条件计算总数并读取当前页商品摘要。
    public PublicProductPage findPage(PublicProductQuery query) {
        // 设置SQL 条件及绑定参数：按公开目录的类目子树、品牌和最低售价范围构造参数化 SQL 条件。
        SqlFilter filter = buildListFilter(query);
        // 价格上下限任一存在时，分页前必须先求启用 SKU 最低价以准确筛选。
        boolean priceFiltered = query.minPrice() != null || query.maxPrice() != null;
        // 采用价格排序时，分页前必须先求最低售价以选出正确的当前页。
        boolean priceOrdered = query.sort() != PublicProductQuery.Sort.CATALOG;
        // 价格筛选或价格排序需要分页前求最低售价；否则可先筛出本页 ID 再补充价格。
        boolean needsPriceBeforePaging = priceFiltered || priceOrdered;
        // 设置满足条件的总记录数：执行参数化单值查询，读取数量或存在性结果。
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) " + (priceFiltered ? PUBLIC_LIST_FROM : PUBLIC_LIST_ELIGIBLE_FROM) + filter.sql(),
                Long.class,
                filter.arguments().toArray());

        // Materialize the bounded page before cover/default-SKU projections. Price filters
        // and ordering still use the minimum over every enabled SKU in the whole match set.
        // 设置先筛选当前页商品 ID 的 SQL：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
        String pageSelection = "SELECT p.id" + (needsPriceBeforePaging ? ", sku_price.min_price" : "")
                // 需要价格筛选或排序时关联 SKU 最低价，否则使用存在性检查缩小分页前的数据处理量。
                + " " + (needsPriceBeforePaging ? PUBLIC_LIST_FROM : PUBLIC_LIST_ELIGIBLE_FROM)
                // 按统一显示顺序排序当前类目列表。
                + filter.sql() + orderBy(query.sort(), "sku_price.min_price") + " LIMIT ? OFFSET ?";
        // 设置当前查询中最低售价的 SQL 表达式：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
        String minimumPrice = needsPriceBeforePaging ? "page_ids.min_price" : """
                (SELECT MIN(price_sku.sale_price) FROM mall_sku price_sku
                 WHERE price_sku.product_id = p.id AND price_sku.status = 'ENABLED'
                   AND price_sku.deleted_at IS NULL)
                """;
        // 分页先选商品 ID，再补齐商品文本、封面、最低售价及可购买默认 SKU，减少详情子查询的处理范围。
        String listSql = """
                SELECT p.id,
                       p.title,
                       COALESCE(b.name, '') AS brand_name,
                       %s AS min_price,
                       p.category_id,
                       c.name AS category_name,
                       COALESCE(p.subtitle, '') AS subtitle,
                       (SELECT pm.file_id
                        FROM mall_product_media pm
                        JOIN sys_file_object f ON f.id = pm.file_id
                        WHERE pm.product_id = p.id
                          AND pm.media_type = 'IMAGE'
                          AND f.biz_type = 'PRODUCT_MEDIA'
                          AND f.status = 'ACTIVE'
                          AND f.deleted_at IS NULL
                        ORDER BY pm.is_main DESC, pm.sort_order, pm.id
                        LIMIT 1) AS cover_file_id,
                       (SELECT s.id
                        FROM mall_sku s
                        WHERE s.product_id = p.id
                          AND s.status = 'ENABLED'
                          AND s.deleted_at IS NULL
                          AND EXISTS (
                            SELECT 1
                            FROM mall_inventory i
                            JOIN mall_warehouse w
                              ON w.id = i.warehouse_id AND w.status = 'ENABLED'
                            WHERE i.sku_id = s.id AND i.available_qty > 0
                          )
                        ORDER BY s.sort_order, s.id
                        LIMIT 1) AS default_sku_id
                FROM (%s) page_ids
                JOIN mall_product p ON p.id = page_ids.id
                JOIN mall_category c ON c.id = p.category_id
                LEFT JOIN mall_brand b ON b.id = p.brand_id
                """.formatted(minimumPrice, pageSelection) + orderBy(query.sort(), "page_ids.min_price");
        // 设置列表查询使用的绑定参数：可按顺序追加的列表。
        List<Object> listArguments = new ArrayList<>(filter.arguments());
        // 按 SQL 占位符的顺序绑定当前筛选值，避免把外部值直接拼入 SQL。
        listArguments.add(query.size());
        // 按 SQL 占位符的顺序绑定当前筛选值，避免把外部值直接拼入 SQL。
        listArguments.add((long) (query.page() - 1) * query.size());
        // 设置当前页数据：执行参数化 SQL，并把结果行映射为目录数据。
        List<PublicProductSummary> items = jdbcTemplate.query(
                // 传入查询当前页详情的 SQL。
                listSql,
                (resultSet, rowNumber) -> toSummary(resultSet),
                // 传入toArray字段。
                listArguments.toArray());
        // 返回商品分页结果。
        return new PublicProductPage(items, total == null ? 0 : total, query.page(), query.size());
    }

    // 实现接口约定的目录操作。
    @Override
    // 仅从指定候选商品 ID 中读取公开可见的商品摘要。
    public List<PublicProductSummary> findSummariesByIds(List<Long> productIds) {
        // 限制候选集合最多 100 个且每个 ID 为正数，防止无界回查。
        if (productIds == null || productIds.size() > 100
                || productIds.stream().anyMatch(id -> id == null || id <= 0)) {
            // 抛出错误：卡片回查只接受最多 100 个正数候选 ID。
            throw new IllegalArgumentException("Card enrichment requires at most 100 positive IDs.");
        }
        // 候选 ID 列表为空，直接返回空列表，避免扩大到全目录。
        if (productIds.isEmpty()) { return List.of(); }
        // 设置与 ID 数量一致的 SQL 占位符：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
        String placeholders = String.join(",", Collections.nCopies(productIds.size(), "?"));
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
        return jdbcTemplate.query("""
                SELECT p.id, p.title, COALESCE(b.name, '') AS brand_name,
                       MIN(valid_sku.sale_price) AS min_price, p.category_id, c.name AS category_name,
                       COALESCE(p.subtitle, '') AS subtitle,
                       (SELECT pm.file_id FROM mall_product_media pm
                        JOIN sys_file_object f ON f.id = pm.file_id
                        WHERE pm.product_id = p.id AND pm.media_type = 'IMAGE'
                          AND f.biz_type = 'PRODUCT_MEDIA' AND f.status = 'ACTIVE' AND f.deleted_at IS NULL
                        ORDER BY pm.is_main DESC, pm.sort_order, pm.id LIMIT 1) AS cover_file_id,
                       (SELECT s.id FROM mall_sku s
                        WHERE s.product_id = p.id AND s.status = 'ENABLED' AND s.deleted_at IS NULL
                          AND EXISTS (SELECT 1 FROM mall_inventory i
                            JOIN mall_warehouse w ON w.id = i.warehouse_id AND w.status = 'ENABLED'
                            WHERE i.sku_id = s.id AND i.available_qty > 0)
                        ORDER BY s.sort_order, s.id LIMIT 1) AS default_sku_id
                FROM mall_product p
                JOIN mall_category c ON c.id = p.category_id AND c.status = 'ENABLED' AND c.deleted_at IS NULL
                LEFT JOIN mall_brand b ON b.id = p.brand_id AND b.status = 'ENABLED' AND b.deleted_at IS NULL
                JOIN mall_sku valid_sku ON valid_sku.product_id = p.id
                  AND valid_sku.status = 'ENABLED' AND valid_sku.deleted_at IS NULL
                WHERE p.status = 'ON_SALE' AND p.deleted_at IS NULL AND p.id IN (
                """ + placeholders + ") GROUP BY p.id, p.title, b.name, p.category_id, c.name, p.subtitle",
                (resultSet, rowNumber) -> toSummary(resultSet), productIds.toArray());
    }

    // 实现接口约定的目录操作。
    @Override
    // 仅回查指定候选，要求同一个 SKU 同时满足预算、规格和库存条件，再选每商品价格最低的合格 SKU。
    public List<PublicProductSummary> findGuideEligibleByIds(List<Long> productIds, String categoryId,
            // 导购预算下限。
            BigDecimal budgetMin, BigDecimal budgetMax, Map<String, String> specs,
            // 需要排除的品牌名称。
            List<String> excludeBrands, boolean onlyInStock) {
        // 候选 ID 列表为空，直接返回空列表，避免扩大到全目录。
        if (productIds.isEmpty()) return List.of();
        // 候选集合过大或包含非法 ID，拒绝扩大范围查询。
        if (productIds.size() > 100 || productIds.stream().anyMatch(id -> id == null || id <= 0)) {
            // 抛出错误：导购回查必须使用有界的正数候选 ID。
            throw new IllegalArgumentException("Guide eligibility must use bounded candidate IDs.");
        }
        // 设置SQL 绑定参数：可按顺序追加的列表。
        List<Object> args = new ArrayList<>(productIds);
        // 设置SKU 记录或查询条件：用于逐段拼接文本的构造器。
        StringBuilder sku = new StringBuilder("s.product_id IN ("
                // 按候选 ID 数量生成问号占位符，实际 ID 仍单独参数绑定。
                + String.join(",", Collections.nCopies(productIds.size(), "?"))
                + ") AND s.status='ENABLED' AND s.deleted_at IS NULL");
        // 设置了预算下限，限制同一个候选 SKU 的销售价不低于下限。
        if (budgetMin != null) { sku.append(" AND s.sale_price>=?"); args.add(budgetMin); }
        // 设置了预算上限，限制同一个候选 SKU 的销售价不高于上限。
        if (budgetMax != null) { sku.append(" AND s.sale_price<=?"); args.add(budgetMax); }
        // 逐条将受控规格约束加入同一个 SKU 的 SQL 条件。
        specs.forEach((code, value) -> {
            // 追加受控的 SQL 条件片段，参数值由对应的参数列表绑定。
            sku.append(" AND BINARY JSON_UNQUOTE(JSON_EXTRACT(s.spec_json,?))=BINARY ?");
            // 按 SQL 占位符的顺序绑定当前筛选值、待处理的值，避免把外部值直接拼入 SQL。
            args.add("$.\"" + code + "\""); args.add(value);
        });
        // 只接受启用仓库中有可用库存的同一个候选 SKU。
        if (onlyInStock) sku.append("""
                 AND EXISTS (SELECT 1 FROM mall_inventory i JOIN mall_warehouse w ON w.id=i.warehouse_id
                   WHERE i.sku_id=s.id AND i.available_qty>0 AND w.status='ENABLED')
                """);
        // 设置商品记录：用于逐段拼接文本的构造器。
        StringBuilder product = new StringBuilder("p.status='ON_SALE' AND p.deleted_at IS NULL"
                + " AND (p.brand_id IS NULL OR (b.status='ENABLED' AND b.deleted_at IS NULL))");
        // 存在类目约束，继续按指定类目读取或校验。
        if (categoryId != null) { product.append(" AND p.category_id=?"); args.add(Long.parseLong(categoryId)); }
        // 存在排除品牌约束，补充带占位符的品牌过滤。
        if (!excludeBrands.isEmpty()) {
            // 追加受控的 SQL 条件片段，参数值由对应的参数列表绑定。
            product.append(" AND (b.id IS NULL OR BINARY b.name NOT IN (")
                    // 继续拼接受控 SQL 片段，外部输入仍通过占位符绑定。
                    .append(String.join(",", Collections.nCopies(excludeBrands.size(), "?"))).append("))");
            // 按 SQL 占位符的顺序绑定需要排除的品牌名称，避免把外部值直接拼入 SQL。
            args.addAll(excludeBrands);
        }
        // All hard constraints apply to the same SKU. No keyword/whole-catalog fallback is possible.
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
        return jdbcTemplate.query("""
                WITH eligible_skus AS (
                  SELECT s.id,s.product_id,s.sale_price,
                    ROW_NUMBER() OVER (PARTITION BY s.product_id ORDER BY s.sale_price,s.sort_order,s.id) AS rn
                  FROM mall_sku s WHERE
                """ + sku + """
                ) SELECT p.id,p.title,COALESCE(b.name,'') AS brand_name,s.sale_price AS min_price,
                    p.category_id,c.name AS category_name,COALESCE(p.subtitle,'') AS subtitle,
                    (SELECT pm.file_id FROM mall_product_media pm
                     JOIN sys_file_object f ON f.id=pm.file_id
                     WHERE pm.product_id=p.id AND pm.media_type='IMAGE'
                       AND f.biz_type='PRODUCT_MEDIA' AND f.status='ACTIVE' AND f.deleted_at IS NULL
                     ORDER BY pm.is_main DESC,pm.sort_order,pm.id LIMIT 1) AS cover_file_id,
                    s.id AS default_sku_id
                  FROM eligible_skus s JOIN mall_product p ON p.id=s.product_id
                  JOIN mall_category c ON c.id=p.category_id AND c.status='ENABLED' AND c.deleted_at IS NULL
                  LEFT JOIN mall_brand b ON b.id=p.brand_id
                  WHERE s.rn=1 AND
                """ + product, (rs, row) -> toSummary(rs), args.toArray());
    }

    // 实现接口约定的目录操作。
    @Override
    // 读取未删除的商品主体，再补齐媒体、SKU 与规格轴等详情。
    public Optional<PublicProductDetail> findDetail(long productId) {
        // 设置数据库查询得到的行：执行参数化 SQL，并把结果行映射为目录数据。
        List<ProductRow> rows = jdbcTemplate.query("""
                SELECT p.id,
                       p.title,
                       p.subtitle,
                       p.selling_points,
                       p.detail_html,
                       p.service_policy,
                       p.category_id,
                       c.name AS category_name,
                       COALESCE(b.name, '') AS brand_name
                FROM mall_product p
                JOIN mall_category c ON c.id = p.category_id
                LEFT JOIN mall_brand b ON b.id = p.brand_id
                WHERE p.id = ?
                  AND p.status = 'ON_SALE'
                  AND p.deleted_at IS NULL
                """, (resultSet, rowNumber) -> toProductRow(resultSet), productId);
        // 数据库没有返回记录，向调用方返回空 Optional。
        if (rows.isEmpty()) {
            // 返回未找到可用数据的空 Optional。
            return Optional.empty();
        }

        // 设置商品记录：取得已经完成数量校验的首条结果。
        ProductRow product = rows.getFirst();
        // 设置商品图片文件 ID 列表：只读取有效图片文件，按主图优先和显示顺序返回文件 ID。
        List<Long> imageFileIds = findImageFileIds(productId);
        // 设置查询得到的 SKU 行：读取商品 SKU 并汇总启用仓库可用库存，用于详情显示。
        List<SkuRow> skuRows = findSkus(productId);
        // 设置按 SKU ID 分组的规格映射：按 SKU 分组读取规格名称和值，保持数据库定义的显示顺序。
        Map<Long, LinkedHashMap<String, String>> specsBySku = findSkuSpecs(productId);
        // 设置商品的 SKU 集合：查询得到的 SKU 行的stream。
        List<PublicProductSku> skus = skuRows.stream()
                // 将每条已读取数据转换为所需的商品结果结构。
                .map(row -> new PublicProductSku(
                        // 向当前命令、记录或响应传入记录标识。
                        row.id(),
                        // 向当前命令、记录或响应传入业务编码。
                        row.code(),
                        // 向当前命令、记录或响应传入记录标识。
                        immutableSpecs(specsBySku.get(row.id())),
                        // 向当前命令、记录或响应传入商品或 SKU 的价格。
                        row.price(),
                        // 传入启用仓库的可用库存提示字段。
                        row.stockHint()))
                // 收集转换后的元素，形成不可修改的结果列表。
                .toList();

        // 读取未删除的商品主体，再补齐媒体、SKU 与规格轴等详情。
        return Optional.of(new PublicProductDetail(
                // 向当前命令、记录或响应传入记录标识。
                product.id(),
                // 向当前命令、记录或响应传入商品标题。
                product.title(),
                // 向当前命令、记录或响应传入商品副标题。
                product.subtitle(),
                // 向当前命令、记录或响应传入品牌名称或记录。
                product.brand(),
                // 向当前命令、记录或响应传入类目 ID。
                product.categoryId(),
                // 向当前命令、记录或响应传入类目名称。
                product.categoryName(),
                // 向当前命令、记录或响应传入商品卖点。
                product.sellingPoints(),
                // 向当前命令、记录或响应传入描述文本。
                product.description(),
                // 向当前命令、记录或响应传入售后服务说明。
                product.servicePolicy(),
                // 传入商品图片文件 ID 列表。
                imageFileIds,
                findAttributes(productId),
                // 传入商品的 SKU 集合。
                skus,
                buildAxes(skus)));
    }

    // 只读取有效图片文件，按主图优先和显示顺序返回文件 ID。
    private List<Long> findImageFileIds(long productId) {
        // 返回执行参数化查询并读取简单类型列表。
        return jdbcTemplate.queryForList("""
                SELECT pm.file_id
                FROM mall_product_media pm
                JOIN sys_file_object f ON f.id = pm.file_id
                WHERE pm.product_id = ?
                  AND pm.media_type = 'IMAGE'
                  AND f.biz_type = 'PRODUCT_MEDIA'
                  AND f.status = 'ACTIVE'
                  AND f.deleted_at IS NULL
                ORDER BY pm.is_main DESC, pm.sort_order, pm.id
                """, Long.class, productId);
    }

    // 读取商品 SKU 并汇总启用仓库可用库存，用于详情显示。
    private List<SkuRow> findSkus(long productId) {
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
        return jdbcTemplate.query("""
                SELECT s.id,
                       s.sku_code,
                       s.sale_price,
                       COALESCE(SUM(CASE
                         WHEN w.status = 'ENABLED' THEN i.available_qty
                         ELSE 0
                       END), 0) AS stock_hint
                FROM mall_sku s
                LEFT JOIN mall_inventory i ON i.sku_id = s.id
                LEFT JOIN mall_warehouse w ON w.id = i.warehouse_id
                WHERE s.product_id = ?
                  AND s.status = 'ENABLED'
                  AND s.deleted_at IS NULL
                GROUP BY s.id, s.sku_code, s.sale_price, s.sort_order
                ORDER BY s.sort_order, s.id
                """, (resultSet, rowNumber) -> new SkuRow(
                resultSet.getLong("id"),
                resultSet.getString("sku_code"),
                resultSet.getBigDecimal("sale_price"),
                resultSet.getLong("stock_hint")), productId);
    }

    // 按 SKU 分组读取规格名称和值，保持数据库定义的显示顺序。
    private Map<Long, LinkedHashMap<String, String>> findSkuSpecs(long productId) {
        // 设置本次组装的结果：保持插入顺序的映射。
        Map<Long, LinkedHashMap<String, String>> result = new LinkedHashMap<>();
        // 此文本块保存参数化 SQL 的固定结构；外部条件值通过 JDBC 参数绑定。
        jdbcTemplate.query("""
                SELECT ss.sku_id, a.name AS attribute_name, ss.value_text
                FROM mall_sku_spec ss
                JOIN mall_sku s ON s.id = ss.sku_id
                JOIN mall_attribute a ON a.id = ss.attribute_id
                WHERE s.product_id = ?
                  AND s.status = 'ENABLED'
                  AND s.deleted_at IS NULL
                ORDER BY ss.sort_order, a.name, a.attribute_code, ss.attribute_id, ss.sku_id
                """, (RowCallbackHandler) resultSet -> result
                        // 第一次遇到该父节点、SKU 或规格轴时创建分组容器。
                        .computeIfAbsent(resultSet.getLong("sku_id"), ignored -> new LinkedHashMap<>())
                        // 把当前规格名称及值写入相应 SKU 的规格映射。
                        .put(resultSet.getString("attribute_name"),
                                resultSet.getString("value_text")), productId);
        // 返回按当前 SKU 分组的规格名称和值映射。
        return result;
    }

    // 读取启用属性，按属性类型格式化为可展示的规格参数。
    private List<PublicProductAttribute> findAttributes(long productId) {
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
        return jdbcTemplate.query("""
                SELECT a.name,
                       a.value_type,
                       a.unit,
                       pa.value_text,
                       pa.value_num,
                       pa.value_bool,
                       pa.option_code
                FROM mall_product_attribute pa
                JOIN mall_attribute a ON a.id = pa.attribute_id
                WHERE pa.product_id = ?
                  AND a.status = 'ENABLED'
                ORDER BY pa.sort_order, a.name, a.attribute_code, a.id, pa.id
                """, (resultSet, rowNumber) -> new PublicProductAttribute(
                resultSet.getString("name"), formatAttributeValue(resultSet)), productId);
    }

    // 从 JDBC 结果行提取商品主体字段，保留可空字段语义并解析卖点。
    private ProductRow toProductRow(ResultSet resultSet) throws SQLException {
        // 返回商品主体数据库行。
        return new ProductRow(
                resultSet.getLong("id"),
                resultSet.getString("title"),
                valueOrEmpty(resultSet.getString("subtitle")),
                resultSet.getString("brand_name"),
                resultSet.getLong("category_id"),
                resultSet.getString("category_name"),
                parseSellingPoints(resultSet.getString("selling_points")),
                valueOrEmpty(resultSet.getString("detail_html")),
                valueOrEmpty(resultSet.getString("service_policy")));
    }

    // 按公开目录的类目子树、品牌和最低售价范围构造参数化 SQL 条件。
    private SqlFilter buildListFilter(PublicProductQuery query) {
        // 设置SQL 条件构造器：用于逐段拼接文本的构造器。
        StringBuilder sql = new StringBuilder();
        // 设置按占位符顺序排列的 SQL 参数：可按顺序追加的列表。
        List<Object> arguments = new ArrayList<>();
        // 存在类目筛选，追加目标类目及其后代的范围条件。
        if (query.categoryId() != null) {
            // 追加受控的 SQL 条件片段，参数值由对应的参数列表绑定。
            sql.append("""
                    AND EXISTS (
                      SELECT 1
                      FROM mall_category root
                      WHERE root.id = ?
                        AND root.status = 'ENABLED'
                        AND root.deleted_at IS NULL
                        AND (c.id = root.id OR c.path LIKE CONCAT(
                          root.path, CAST(root.id AS CHAR), '/%'))
                    )
                    """);
            // 按 SQL 占位符的顺序绑定当前筛选值，避免把外部值直接拼入 SQL。
            arguments.add(query.categoryId());
        }
        // 存在品牌筛选，要求品牌名称匹配且品牌启用未删除。
        if (query.brand() != null) {
            // 追加受控的 SQL 条件片段，参数值由对应的参数列表绑定。
            sql.append("""
                    AND b.name = ?
                    AND b.status = 'ENABLED'
                    AND b.deleted_at IS NULL
                    """);
            // 按 SQL 占位符的顺序绑定当前筛选值，避免把外部值直接拼入 SQL。
            arguments.add(query.brand());
        }
        // 设置了最低价，限制商品启用 SKU 的最低售价。
        if (query.minPrice() != null) {
            // 追加受控的 SQL 条件片段，参数值由对应的参数列表绑定。
            sql.append("AND sku_price.min_price >= ?\n");
            // 按 SQL 占位符的顺序绑定当前筛选值，避免把外部值直接拼入 SQL。
            arguments.add(query.minPrice());
        }
        // 设置了最高价，限制商品启用 SKU 的最低售价。
        if (query.maxPrice() != null) {
            // 追加受控的 SQL 条件片段，参数值由对应的参数列表绑定。
            sql.append("AND sku_price.min_price <= ?\n");
            // 按 SQL 占位符的顺序绑定当前筛选值，避免把外部值直接拼入 SQL。
            arguments.add(query.maxPrice());
        }
        // 返回参数化 SQL 条件及绑定参数。
        return new SqlFilter(sql.toString(), List.copyOf(arguments));
    }

    // 从受控排序枚举生成 SQL 排序片段，以商品 ID 保证同值情况下顺序稳定。
    private String orderBy(PublicProductQuery.Sort sort, String minimumPrice) {
        // 返回根据受控枚举或属性类型选择对应的处理分支。
        return switch (sort) {
            // 对价格升序使用对应的规范化、显示或排序规则。
            case PRICE_ASC -> " ORDER BY " + minimumPrice + " ASC, p.id DESC";
            // 对价格降序使用对应的规范化、显示或排序规则。
            case PRICE_DESC -> " ORDER BY " + minimumPrice + " DESC, p.id DESC";
            // 对目录默认排序使用对应的规范化、显示或排序规则。
            case CATALOG -> " ORDER BY p.updated_at DESC, p.id DESC";
        };
    }

    // 从 JDBC 结果行组装商品摘要，保留封面或默认 SKU 的空值。
    private PublicProductSummary toSummary(ResultSet resultSet) throws SQLException {
        // 设置封面文件 ID：读取数据库列 cover_file_id（封面文件 ID）。
        long coverFileId = resultSet.getLong("cover_file_id");
        // 设置保留数据库空值的封面 ID：区分数据库 NULL 与 JDBC 读取基本类型时得到的零值。
        Long nullableCoverFileId = resultSet.wasNull() ? null : coverFileId;
        // 设置可购买的默认 SKU ID：读取数据库列 default_sku_id（可购买的默认 SKU ID）。
        long defaultSkuId = resultSet.getLong("default_sku_id");
        // 设置保留空值的默认 SKU ID：区分数据库 NULL 与 JDBC 读取基本类型时得到的零值。
        Long nullableDefaultSkuId = resultSet.wasNull() ? null : defaultSkuId;
        // 返回商品摘要。
        return new PublicProductSummary(
                resultSet.getLong("id"),
                resultSet.getString("title"),
                resultSet.getString("brand_name"),
                resultSet.getBigDecimal("min_price"),
                // 传入保留数据库空值的封面 ID。
                nullableCoverFileId,
                resultSet.getLong("category_id"),
                resultSet.getString("category_name"),
                resultSet.getString("subtitle"),
                // 传入保留空值的默认 SKU ID。
                nullableDefaultSkuId);
    }

    // 解析卖点 JSON 数组，仅保留非空文本；错误数据抛出明确异常。
    private List<String> parseSellingPoints(String json) {
        // 数据库没有卖点 JSON，返回空卖点列表。
        if (json == null || json.isBlank()) {
            // 返回空的不可变列表。
            return List.of();
        }
        // 执行可能失败的解析、读取或编码，并在异常分支保持明确的失败语义。
        try {
            // 设置解析得到的 JSON 节点：将存储的 JSON 解析为可检查类型的节点树。
            JsonNode node = objectMapper.readTree(json);
            // 卖点数据不是 JSON 数组，按存储数据异常处理。
            if (!node.isArray()) {
                // 抛出错误：公开商品卖点必须是 JSON 数组。
                throw new IllegalStateException("Published product selling_points must be an array.");
            }
            // 设置解析得到的商品卖点：可按顺序追加的列表。
            List<String> points = new ArrayList<>();
            // 逐项检查卖点数组，只收集非空文本。
            node.forEach(item -> {
                // 只接收非空文本卖点，忽略其他 JSON 元素。
                if (item.isTextual() && !item.textValue().isBlank()) {
                    // 收集已通过非空、长度和去重检查的卖点或选项。
                    points.add(item.textValue());
                }
            });
            // 返回保持元素顺序的不可修改集合副本，防止调用方更改快照。
            return List.copyOf(points);
        // 捕获此处解析或内部处理异常，并按当前操作约定返回错误。
        } catch (Exception exception) {
            // 抛出错误：目录数据或内部处理状态不一致。
            throw new IllegalStateException("Failed to read published product selling_points.", exception);
        }
    }

    // 按属性类型格式化数值、布尔、选项或文本，形成展示值。
    private String formatAttributeValue(ResultSet resultSet) throws SQLException {
        // 设置媒体或属性类型：读取数据库列 value_type（属性值类型）。
        String type = resultSet.getString("value_type");
        // 返回根据受控枚举或属性类型选择对应的处理分支。
        return switch (type) {
            // 对数值属性使用对应的规范化、显示或排序规则，读取数据库列 value_num（数值属性值）。
            case "NUMBER" -> formatNumber(resultSet.getBigDecimal("value_num"),
                    resultSet.getString("unit"));
            // 对布尔属性使用对应的规范化、显示或排序规则，读取数据库列 value_bool（布尔属性值）。
            case "BOOLEAN" -> resultSet.getBoolean("value_bool") ? "是" : "否";
            // 对选项属性使用对应的规范化、显示或排序规则，优先使用非空文本，否则使用备用文本并处理 null。
            case "OPTION" -> firstNonBlank(
                    resultSet.getString("value_text"), resultSet.getString("option_code"));
            // 其余取值按当前字段的默认转换规则处理。
            default -> valueOrEmpty(resultSet.getString("value_text"));
        };
    }

    // 去掉数值末尾无意义的零，并在存在单位时拼接单位。
    private String formatNumber(BigDecimal value, String unit) {
        // 未提供可选值，按当前字段的空值规则处理。
        if (value == null) {
            // 去掉数值末尾无意义的零，并在存在单位时拼接单位。
            return "";
        }
        // 设置解析后的数值：去掉无意义的末尾零并使用普通十进制文本。
        String number = value.stripTrailingZeros().toPlainString();
        // 返回根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
        return unit == null || unit.isBlank() ? number : number + " " + unit;
    }

    // 优先使用非空文本，否则使用备用文本并处理 null。
    private String firstNonBlank(String first, String second) {
        // 返回根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
        return first != null && !first.isBlank() ? first : valueOrEmpty(second);
    }

    // 把数据库中的可空文本转换为空字符串，简化展示。
    private String valueOrEmpty(String value) {
        // 返回根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
        return value == null ? "" : value;
    }

    // 复制规格映射并保持插入顺序，避免调用方改写已组装的详情。
    private Map<String, String> immutableSpecs(Map<String, String> specs) {
        // 没有规格数据，返回空映射。
        if (specs == null || specs.isEmpty()) {
            // 返回空的不可变映射。
            return Map.of();
        }
        // 返回保持元素顺序的不可修改集合副本，防止调用方更改快照。
        return Collections.unmodifiableMap(new LinkedHashMap<>(specs));
    }

    // 遍历 SKU 规格，按规格名称聚合并去重可选值，生成前端规格轴。
    private List<PublicProductSpecAxis> buildAxes(List<PublicProductSku> skus) {
        // 设置按规格名称去重汇总的可选值：保持插入顺序的映射。
        Map<String, LinkedHashSet<String>> valuesByAxis = new LinkedHashMap<>();
        // 逐项处理SKU 记录或查询条件，完成集合中每个元素的校验或结果组装。
        for (PublicProductSku sku : skus) {
            // 遍历当前 SKU 的每个规格轴，将可选值汇总到保持顺序的去重集合。
            sku.specs().forEach((name, value) -> valuesByAxis
                    // 第一次遇到该父节点、SKU 或规格轴时创建分组容器。
                    .computeIfAbsent(name, ignored -> new LinkedHashSet<>())
                    // 将当前值加入按顺序收集的结果。
                    .add(value));
        }
        // 返回为当前集合建立逐项转换的数据流。
        return valuesByAxis.entrySet().stream()
                // 将每条已读取数据转换为所需的商品结果结构。
                .map(entry -> new PublicProductSpecAxis(
                        // 规格轴名称取映射键，可选值按收集顺序复制为不可修改列表。
                        entry.getKey(), List.copyOf(entry.getValue())))
                // 收集转换后的元素，形成不可修改的结果列表。
                .toList();
    }

    // 定义商品主体数据库行。
    private record ProductRow(
            // 记录标识。
            long id,
            // 商品标题。
            String title,
            // 商品副标题。
            String subtitle,
            // 品牌名称或记录。
            String brand,
            // 类目 ID。
            long categoryId,
            // 类目名称。
            String categoryName,
            // 商品卖点。
            List<String> sellingPoints,
            // 描述文本。
            String description,
            // 售后服务说明。
            String servicePolicy) {
    }

    // 定义SKU 数据库行。
    private record SkuRow(long id, String code, BigDecimal price, long stockHint) {
    }

    // 定义参数化 SQL 条件及绑定参数。
    private record SqlFilter(String sql, List<Object> arguments) {
    }
}
