// 商品目录模块的数据库与缓存实现包。
package com.example.smartmall.catalog.infrastructure;

// 引入商品完整详情。
import com.example.smartmall.catalog.domain.ManagedProductDetail;
// 引入管理端媒体关联数据。
import com.example.smartmall.catalog.domain.ManagedProductDetail.ManagedProductMedia;
// 引入管理端 SKU、价格、库存提示和版本。
import com.example.smartmall.catalog.domain.ManagedProductDetail.ManagedProductSku;
// 引入管理端规格轴名称与可选值。
import com.example.smartmall.catalog.domain.ManagedProductDetail.ManagedProductSpecAxis;
// 引入商品分页结果。
import com.example.smartmall.catalog.domain.ManagedProductPage;
// 引入商品仓储查询条件。
import com.example.smartmall.catalog.domain.ManagedProductQuery;
// 引入商品摘要。
import com.example.smartmall.catalog.domain.ManagedProductSummary;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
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
// 通过 JDBC 读取管理端商品、SKU、媒体、库存提示与版本，并基于当前启用用户、角色和权限表核验 catalog:manage 权限。
public class JdbcProductAdministrationRepository implements ProductAdministrationRepository {

    // 管理端列表关联类目、品牌和未删除 SKU 的数量及最低价，并排除已删除商品。
    private static final String MANAGED_LIST_FROM = """
            FROM mall_product p
            JOIN mall_category c ON c.id = p.category_id
            LEFT JOIN mall_brand b ON b.id = p.brand_id
            LEFT JOIN (
              SELECT product_id,
                     COUNT(*) AS sku_count,
                     MIN(sale_price) AS min_price
              FROM mall_sku
              WHERE deleted_at IS NULL
              GROUP BY product_id
            ) sku_summary ON sku_summary.product_id = p.id
            WHERE p.deleted_at IS NULL
            """;

    // 带参数绑定的 JDBC 执行器。
    private final JdbcTemplate jdbcTemplate;
    // JSON 序列化与解析工具。
    private final ObjectMapper objectMapper;

    // 注入商品处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public JdbcProductAdministrationRepository(
            // 带参数绑定的 JDBC 执行器。
            JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        // 保存注入的带参数绑定的 JDBC 执行器。
        this.jdbcTemplate = jdbcTemplate;
        // 保存注入的JSON 序列化与解析工具。
        this.objectMapper = objectMapper;
    }

    // 实现接口约定的目录操作。
    @Override
    // 实时检查用户、角色及权限是否启用，并要求具备 catalog:manage 权限。
    public boolean mayManage(long actor) {
        // 返回执行参数化单值查询，读取数量或存在性结果。
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                    JOIN sys_user_role ur ON ur.user_id=u.id
                    JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=r.id
                    JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='catalog:manage'
                    WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actor));
    }

    // 实现接口约定的目录操作。
    @Override
    // 按筛选条件计算总数并读取当前页商品摘要。
    public ManagedProductPage findPage(ManagedProductQuery query) {
        // 设置SQL 条件及绑定参数：按管理端关键字、类目子树与状态构造参数化 SQL 条件。
        SqlFilter filter = buildFilter(query);
        // 设置满足条件的总记录数：执行参数化单值查询，读取数量或存在性结果。
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) " + MANAGED_LIST_FROM + filter.sql(),
                Long.class,
                filter.arguments().toArray());

        // 查询当前页商品编号、类目、品牌、SKU 汇总、封面与数据库和搜索版本，供管理列表展示。
        String listSql = """
                SELECT p.id,
                       p.product_no,
                       p.title,
                       COALESCE(b.name, '') AS brand_name,
                       p.category_id,
                       c.name AS category_name,
                       COALESCE(sku_summary.sku_count, 0) AS sku_count,
                       p.status,
                       p.version,
                       p.search_version,
                       p.updated_at,
                       COALESCE(sku_summary.min_price, 0.00) AS min_price,
                       (SELECT pm.file_id
                        FROM mall_product_media pm
                        JOIN sys_file_object f ON f.id = pm.file_id
                        WHERE pm.product_id = p.id
                          AND pm.media_type = 'IMAGE'
                          AND f.biz_type = 'PRODUCT_MEDIA'
                          AND f.status = 'ACTIVE'
                          AND f.deleted_at IS NULL
                        ORDER BY pm.is_main DESC, pm.sort_order, pm.id
                        LIMIT 1) AS cover_file_id
                """ + MANAGED_LIST_FROM + filter.sql()
                // 按更新时间和 ID 倒序稳定分页，页大小与偏移量继续使用占位符。
                + " ORDER BY p.updated_at DESC, p.id DESC LIMIT ? OFFSET ?";
        // 设置按占位符顺序排列的 SQL 参数：可按顺序追加的列表。
        List<Object> arguments = new ArrayList<>(filter.arguments());
        // 按 SQL 占位符的顺序绑定当前筛选值，避免把外部值直接拼入 SQL。
        arguments.add(query.size());
        // 按 SQL 占位符的顺序绑定当前筛选值，避免把外部值直接拼入 SQL。
        arguments.add((long) (query.page() - 1) * query.size());
        // 设置当前页数据：执行参数化 SQL，并把结果行映射为目录数据。
        List<ManagedProductSummary> items = jdbcTemplate.query(
                // 传入查询当前页详情的 SQL。
                listSql,
                (resultSet, rowNumber) -> toSummary(resultSet),
                // 传入toArray字段。
                arguments.toArray());
        // 返回商品分页结果。
        return new ManagedProductPage(
                items, total == null ? 0 : total, query.page(), query.size());
    }

    // 实现接口约定的目录操作。
    @Override
    // 读取未删除的商品主体，再补齐媒体、SKU 与规格轴等详情。
    public Optional<ManagedProductDetail> findDetail(long productId) {
        // 设置数据库查询得到的行：执行参数化 SQL，并把结果行映射为目录数据。
        List<ProductRow> rows = jdbcTemplate.query("""
                SELECT p.id,
                       p.product_no,
                       p.title,
                       p.subtitle,
                       p.selling_points,
                       p.detail_html,
                       p.service_policy,
                       p.category_id,
                       c.name AS category_name,
                       p.brand_id,
                       COALESCE(b.name, '') AS brand_name,
                       p.status,
                       p.version,
                       p.search_version,
                       p.published_at,
                       p.updated_at
                FROM mall_product p
                JOIN mall_category c ON c.id = p.category_id
                LEFT JOIN mall_brand b ON b.id = p.brand_id
                WHERE p.id = ? AND p.deleted_at IS NULL
                """, (resultSet, rowNumber) -> toProductRow(resultSet), productId);
        // 数据库没有返回记录，向调用方返回空 Optional。
        if (rows.isEmpty()) {
            // 返回未找到可用数据的空 Optional。
            return Optional.empty();
        }

        // 设置商品记录：取得已经完成数量校验的首条结果。
        ProductRow product = rows.getFirst();
        // 设置商品媒体关联列表：读取关联到有效商品媒体文件的记录，主图优先并按排序值排列。
        List<ManagedProductMedia> media = findMedia(productId);
        // 设置查询得到的 SKU 行：读取商品 SKU 并汇总启用仓库可用库存，用于详情显示。
        List<SkuRow> skuRows = findSkus(productId);
        // 设置按 SKU ID 分组的规格映射：按 SKU 分组读取规格名称和值，保持数据库定义的显示顺序。
        Map<Long, LinkedHashMap<String, String>> specsBySku = findSkuSpecs(productId);
        // 设置商品的 SKU 集合：查询得到的 SKU 行的stream。
        List<ManagedProductSku> skus = skuRows.stream()
                // 将每条已读取数据转换为所需的商品结果结构。
                .map(row -> new ManagedProductSku(
                        // 向当前命令、记录或响应传入记录标识。
                        row.id(),
                        // 向当前命令、记录或响应传入业务编码。
                        row.code(),
                        // 向当前命令、记录或响应传入SKU 条码。
                        row.barcode(),
                        // 向当前命令、记录或响应传入记录标识。
                        immutableSpecs(specsBySku.get(row.id())),
                        // 向当前命令、记录或响应传入商品或 SKU 的价格。
                        row.price(),
                        // 向当前命令、记录或响应传入市场参考价。
                        row.marketPrice(),
                        // 向当前命令、记录或响应传入SKU 重量（克）。
                        row.weightGrams(),
                        // 向当前命令、记录或响应传入启用仓库的可用库存提示。
                        row.stockHint(),
                        // 向当前命令、记录或响应传入SKU 是否启用。
                        row.onSale(),
                        // 传入记录版本字段。
                        row.version()))
                // 收集转换后的元素，形成不可修改的结果列表。
                .toList();
        // 读取未删除的商品主体，再补齐媒体、SKU 与规格轴等详情。
        return Optional.of(new ManagedProductDetail(
                // 向当前命令、记录或响应传入记录标识。
                product.id(),
                // 向当前命令、记录或响应传入商品编号。
                product.productNo(),
                // 向当前命令、记录或响应传入商品标题。
                product.title(),
                // 向当前命令、记录或响应传入商品副标题。
                product.subtitle(),
                // 向当前命令、记录或响应传入品牌 ID。
                product.brandId(),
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
                // 向当前命令、记录或响应传入状态。
                product.status(),
                // 向当前命令、记录或响应传入MySQL 中的商品版本。
                product.mysqlVersion(),
                // 向当前命令、记录或响应传入已确认应用到搜索索引的版本。
                product.esVersion(),
                // 向当前命令、记录或响应传入最近上架时间。
                product.publishedAt(),
                // 向当前命令、记录或响应传入最近更新时间。
                product.updatedAt(),
                // 传入商品媒体关联列表。
                media,
                // 传入商品的 SKU 集合。
                skus,
                buildAxes(skus)));
    }

    // 读取关联到有效商品媒体文件的记录，主图优先并按排序值排列。
    private List<ManagedProductMedia> findMedia(long productId) {
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
        return jdbcTemplate.query("""
                SELECT pm.file_id,
                       pm.media_type,
                       pm.is_main,
                       pm.sort_order,
                       COALESCE(pm.alt_text, '') AS alt_text
                FROM mall_product_media pm
                JOIN sys_file_object f ON f.id = pm.file_id
                WHERE pm.product_id = ?
                  AND f.biz_type = 'PRODUCT_MEDIA'
                  AND f.status = 'ACTIVE'
                  AND f.deleted_at IS NULL
                ORDER BY pm.is_main DESC, pm.sort_order, pm.id
                """, (resultSet, rowNumber) -> new ManagedProductMedia(
                resultSet.getLong("file_id"),
                resultSet.getString("media_type"),
                resultSet.getBoolean("is_main"),
                resultSet.getInt("sort_order"),
                resultSet.getString("alt_text")), productId);
    }

    // 读取商品 SKU 并汇总启用仓库可用库存，用于详情显示。
    private List<SkuRow> findSkus(long productId) {
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
        return jdbcTemplate.query("""
                SELECT s.id,
                       s.sku_code,
                       COALESCE(s.barcode, '') AS barcode,
                       s.sale_price,
                       s.market_price,
                       s.weight_grams,
                       s.status,
                       s.version,
                       COALESCE(SUM(CASE
                         WHEN w.status = 'ENABLED' THEN i.available_qty
                         ELSE 0
                       END), 0) AS stock_hint
                FROM mall_sku s
                LEFT JOIN mall_inventory i ON i.sku_id = s.id
                LEFT JOIN mall_warehouse w ON w.id = i.warehouse_id
                WHERE s.product_id = ? AND s.deleted_at IS NULL
                GROUP BY s.id, s.sku_code, s.barcode, s.sale_price, s.market_price,
                         s.weight_grams, s.status, s.version, s.sort_order
                ORDER BY s.sort_order, s.id
                """, (resultSet, rowNumber) -> new SkuRow(
                resultSet.getLong("id"),
                resultSet.getString("sku_code"),
                resultSet.getString("barcode"),
                resultSet.getBigDecimal("sale_price"),
                resultSet.getBigDecimal("market_price"),
                resultSet.getInt("weight_grams"),
                resultSet.getLong("stock_hint"),
                "ENABLED".equals(resultSet.getString("status")),
                resultSet.getInt("version")), productId);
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
                WHERE s.product_id = ? AND s.deleted_at IS NULL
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

    // 从 JDBC 结果行提取商品主体字段，保留可空字段语义并解析卖点。
    private ProductRow toProductRow(ResultSet resultSet) throws SQLException {
        // 设置品牌 ID：读取数据库列 brand_id（品牌 ID）。
        long brandId = resultSet.getLong("brand_id");
        // 设置保留数据库空值的品牌 ID：区分数据库 NULL 与 JDBC 读取基本类型时得到的零值。
        Long nullableBrandId = resultSet.wasNull() ? null : brandId;
        // 设置最近上架时间：读取数据库列 published_at（最近上架时间）。
        var publishedAt = resultSet.getTimestamp("published_at");
        // 返回商品主体数据库行。
        return new ProductRow(
                resultSet.getLong("id"),
                resultSet.getString("product_no"),
                resultSet.getString("title"),
                valueOrEmpty(resultSet.getString("subtitle")),
                // 传入保留数据库空值的品牌 ID。
                nullableBrandId,
                resultSet.getString("brand_name"),
                resultSet.getLong("category_id"),
                resultSet.getString("category_name"),
                parseSellingPoints(resultSet.getString("selling_points")),
                valueOrEmpty(resultSet.getString("detail_html")),
                valueOrEmpty(resultSet.getString("service_policy")),
                resultSet.getString("status"),
                resultSet.getInt("version"),
                resultSet.getLong("search_version"),
                publishedAt == null ? null : publishedAt.toLocalDateTime(),
                resultSet.getTimestamp("updated_at").toLocalDateTime());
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
                // 抛出错误：数据库卖点必须是 JSON 数组。
                throw new IllegalStateException("Product selling_points must be an array.");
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
            throw new IllegalStateException("Failed to read product selling_points.", exception);
        }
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
    private List<ManagedProductSpecAxis> buildAxes(List<ManagedProductSku> skus) {
        // 设置按规格名称去重汇总的可选值：保持插入顺序的映射。
        Map<String, LinkedHashSet<String>> valuesByAxis = new LinkedHashMap<>();
        // 逐项处理SKU 记录或查询条件，完成集合中每个元素的校验或结果组装。
        for (ManagedProductSku sku : skus) {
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
                .map(entry -> new ManagedProductSpecAxis(
                        // 规格轴名称取映射键，可选值按收集顺序复制为不可修改列表。
                        entry.getKey(), List.copyOf(entry.getValue())))
                // 收集转换后的元素，形成不可修改的结果列表。
                .toList();
    }

    // 把数据库中的可空文本转换为空字符串，简化展示。
    private String valueOrEmpty(String value) {
        // 返回根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
        return value == null ? "" : value;
    }

    // 按管理端关键字、类目子树与状态构造参数化 SQL 条件。
    private SqlFilter buildFilter(ManagedProductQuery query) {
        // 设置SQL 条件构造器：用于逐段拼接文本的构造器。
        StringBuilder sql = new StringBuilder();
        // 设置按占位符顺序排列的 SQL 参数：可按顺序追加的列表。
        List<Object> arguments = new ArrayList<>();
        // 存在管理端关键字，追加标题、编号、品牌及 ID 的匹配条件。
        if (query.keyword() != null) {
            // 追加受控的 SQL 条件片段，参数值由对应的参数列表绑定。
            sql.append("""
                    AND LOCATE(LOWER(?), LOWER(CONCAT_WS(' ',
                      p.title, p.product_no, COALESCE(b.name, ''), CAST(p.id AS CHAR)))) > 0
                    """);
            // 按 SQL 占位符的顺序绑定当前筛选值，避免把外部值直接拼入 SQL。
            arguments.add(query.keyword());
        }
        // 存在类目筛选，追加目标类目及其后代的范围条件。
        if (query.categoryId() != null) {
            // 追加受控的 SQL 条件片段，参数值由对应的参数列表绑定。
            sql.append("""
                    AND EXISTS (
                      SELECT 1
                      FROM mall_category root
                      WHERE root.id = ?
                        AND root.deleted_at IS NULL
                        AND (c.id = root.id OR c.path LIKE CONCAT(
                          root.path, CAST(root.id AS CHAR), '/%'))
                    )
                    """);
            // 按 SQL 占位符的顺序绑定当前筛选值，避免把外部值直接拼入 SQL。
            arguments.add(query.categoryId());
        }
        // 存在商品状态筛选，绑定状态枚举值。
        if (query.status() != null) {
            // 追加受控的 SQL 条件片段，参数值由对应的参数列表绑定。
            sql.append("AND p.status = ?\n");
            // 按 SQL 占位符的顺序绑定当前筛选值，避免把外部值直接拼入 SQL。
            arguments.add(query.status().name());
        }
        // 返回参数化 SQL 条件及绑定参数。
        return new SqlFilter(sql.toString(), List.copyOf(arguments));
    }

    // 从 JDBC 结果行组装商品摘要，保留封面或默认 SKU 的空值。
    private ManagedProductSummary toSummary(ResultSet resultSet) throws SQLException {
        // 设置封面文件 ID：读取数据库列 cover_file_id（封面文件 ID）。
        long coverFileId = resultSet.getLong("cover_file_id");
        // 设置保留数据库空值的封面 ID：区分数据库 NULL 与 JDBC 读取基本类型时得到的零值。
        Long nullableCoverFileId = resultSet.wasNull() ? null : coverFileId;
        // 返回商品摘要。
        return new ManagedProductSummary(
                resultSet.getLong("id"),
                resultSet.getString("product_no"),
                resultSet.getString("title"),
                resultSet.getString("brand_name"),
                // 传入保留数据库空值的封面 ID。
                nullableCoverFileId,
                resultSet.getLong("category_id"),
                resultSet.getString("category_name"),
                resultSet.getLong("sku_count"),
                resultSet.getString("status"),
                resultSet.getInt("version"),
                resultSet.getLong("search_version"),
                resultSet.getTimestamp("updated_at").toLocalDateTime(),
                resultSet.getBigDecimal("min_price"));
    }

    // 定义参数化 SQL 条件及绑定参数。
    private record SqlFilter(String sql, List<Object> arguments) {
    }

    // 定义商品主体数据库行。
    private record ProductRow(
            // 记录标识。
            long id,
            // 商品编号。
            String productNo,
            // 商品标题。
            String title,
            // 商品副标题。
            String subtitle,
            // 品牌 ID。
            Long brandId,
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
            String servicePolicy,
            // 状态。
            String status,
            // MySQL 中的商品版本。
            int mysqlVersion,
            // 已确认应用到搜索索引的版本。
            long esVersion,
            // 最近上架时间。
            java.time.LocalDateTime publishedAt,
            // 最近更新时间。
            java.time.LocalDateTime updatedAt) {
    }

    // 定义SKU 数据库行。
    private record SkuRow(
            // 记录标识。
            long id,
            // 业务编码。
            String code,
            // SKU 条码。
            String barcode,
            // 商品或 SKU 的价格。
            BigDecimal price,
            // 市场参考价。
            BigDecimal marketPrice,
            // SKU 重量（克）。
            int weightGrams,
            // 启用仓库的可用库存提示。
            long stockHint,
            // SKU 是否启用。
            boolean onSale,
            // 记录版本。
            int version) {
    }
}
