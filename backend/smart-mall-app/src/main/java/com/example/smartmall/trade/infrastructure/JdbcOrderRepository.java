// 本文件属于交易模块的数据库和 Redis 等外部适配包。
package com.example.smartmall.trade.infrastructure;

// 引入 ApiPaths，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 CheckoutAddressRevision，用于封装结算地址版本与密文，供下单发现预览后发生的地址变化。
import com.example.smartmall.trade.domain.CheckoutAddressRevision;
// 引入 OrderAddressCiphers，用于封装订单固化的收货地址密文和摘要，以字节副本保护快照不被外部修改。
import com.example.smartmall.trade.domain.OrderAddressCiphers;
// 引入 OrderPage，用于封装顾客订单分页，含当前页商品摘要总数及总页数。
import com.example.smartmall.trade.domain.OrderPage;
// 引入 OrderRepository，用于定义本人订单读写、下单地址商品复验、库存预占及订单事务消息的数据访问契约。
import com.example.smartmall.trade.domain.OrderRepository;
// 引入 OrderStatus，用于列出订单状态并将外部状态文本规范化，ALL 表示不筛选状态。
import com.example.smartmall.trade.domain.OrderStatus;
// 引入 OrderSummary，用于封装订单列表使用的主信息金额与商品摘要。
import com.example.smartmall.trade.domain.OrderSummary;
// 引入 PlacedOrder，用于汇总已下单的主信息商品地址与状态时间线，并保护可变数组和列表。
import com.example.smartmall.trade.domain.PlacedOrder;
// 使用 JsonNode 解析或生成 JSON 数据。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 ObjectMapper，用于将快照事件或测试载荷转换为 JSON 的工具。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 ResultSet 读取数据库列或转换数据库时间。
import java.sql.ResultSet;
// 使用 SQLException 读取数据库列或转换数据库时间。
import java.sql.SQLException;
// 引入 ArrayList，用于按顺序收集测试请求或业务明细的列表。
import java.util.ArrayList;
// 引入 HashMap，用于按业务键保存数据的映射。
import java.util.HashMap;
// 使用 LinkedHashMap 保存集合可选结果或处理编码。
import java.util.LinkedHashMap;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Map 保存集合可选结果或处理编码。
import java.util.Map;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 Collectors 保存集合可选结果或处理编码。
import java.util.stream.Collectors;
// 使用 JdbcTemplate 执行参数化 SQL 或映射查询结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Repository;

// 注册数据库访问适配器，便于注入及异常转换。
@Repository
// 通过 JDBC 参数化 SQL 实现本人订单读写、下单地址商品复验、库存预占及订单事务消息。
public class JdbcOrderRepository implements OrderRepository {

    // 准备订单初始待支付状态码：等待用户支付。
    private static final String PENDING_PAYMENT = "PENDING_PAYMENT";
    // 准备待支付状态的页面说明：固定文本“订单已创建，待支付”。
    private static final String PENDING_PAYMENT_LABEL = "订单已创建，待支付";
    // 准备单批查询规格事实的最大数量：500 这一固定数值。
    private static final int SKU_FACT_BATCH_SIZE = 500;

    // 保存JDBC 参数化查询与写入入口依赖或数据，供本类方法复用。
    private final JdbcTemplate jdbcTemplate;
    // 保存JSON 序列化与反序列化工具依赖或数据，供本类方法复用。
    private final ObjectMapper objectMapper;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public JdbcOrderRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        // 保存构造注入的JDBC 参数化查询与写入入口，供后续业务步骤复用。
        this.jdbcTemplate = jdbcTemplate;
        // 保存构造注入的JSON 序列化与反序列化工具，供后续业务步骤复用。
        this.objectMapper = objectMapper;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按用户与幂等键查找已创建订单。
    public Optional<PlacedOrder> findByUserAndIdempotencyKey(long userId, String idempotencyKey) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：订单主表；问号参数由调用处按顺序绑定。
        List<Long> orderIds = jdbcTemplate.queryForList("""
                SELECT id FROM mall_order
                WHERE user_id = ? AND idempotency_key = ?
                """, Long.class, userId, idempotencyKey);
        // 当当前集合或可选结果为空的判断时处理此分支。
        if (orderIds.isEmpty()) {
            // 没有找到符合条件的业务记录，返回空的 Optional 让上层决定缺省值或资源错误。
            return Optional.empty();
        }
        // 返回读取订单主记录并装配地址商品和状态日志所得结果。
        return loadOrder(orderIds.getFirst());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 分页查询当前用户自己的订单。
    public OrderPage findOwnedPage(long userId, OrderStatus status, int page, int size) {
        // 只有指定状态时追加状态占位符，未筛选状态时不改变基础查询。
        String statusClause = status == null ? "" : " AND status = ?";
        // 初始化查询筛选条件的绑定参数，用于按顺序收集本次数据。
        List<Object> filterArguments = new ArrayList<>();
        // 按 SQL 占位符出现的顺序绑定用户编号，使筛选值不会改变 SQL 结构。
        filterArguments.add(userId);
        // 当前状态已提供时才应用该可选值。
        if (status != null) {
            // 按 SQL 占位符出现的顺序绑定当前状态中的名称的文本值，使筛选值不会改变 SQL 结构。
            filterArguments.add(status.name());
        }
        // 准备符合筛选条件的总数：参数化 SQL 返回的单值查询结果。
        Long total = jdbcTemplate.queryForObject(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?" + statusClause,
                // 在当前参数位置传入Long 类型标记。
                Long.class,
                // 在当前参数位置传入按 SQL 占位符顺序排列的绑定参数数组。
                filterArguments.toArray());

        // 初始化包含分页边界的绑定参数，用于按顺序收集本次数据。
        List<Object> pageArguments = new ArrayList<>(filterArguments);
        // 按 SQL 占位符出现的顺序绑定每页条数，使筛选值不会改变 SQL 结构。
        pageArguments.add(size);
        // 按 SQL 占位符出现的顺序绑定请求页码的数值转换结果乘每页条数，使筛选值不会改变 SQL 结构。
        pageArguments.add((long) page * size);
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：订单主表；问号参数由调用处按顺序绑定。
        // 在数据库内限制返回条数或分页范围；按声明的时间编号或仓库规格顺序保持结果与加锁次序稳定。
        List<OrderSummaryRow> rows = jdbcTemplate.query("""
                SELECT id, order_no, status, created_at, updated_at,
                       subtotal, shipping_fee, payable_amount
                FROM mall_order
                WHERE user_id = ?%s
                ORDER BY created_at DESC, id DESC
                LIMIT ? OFFSET ?
                """.formatted(statusClause),
                // 声明逐行读取或批量写入回调，把当前行字段映射到业务对象或 SQL 参数。
                (resultSet, rowNumber) -> new OrderSummaryRow(
                        // 读取数据库 id 列的记录编号并填入当前业务对象。
                        resultSet.getLong("id"),
                        // 读取数据库 order_no 列的订单业务号并填入当前业务对象。
                        resultSet.getString("order_no"),
                        // 读取数据库 status 列的当前状态并填入当前业务对象。
                        resultSet.getString("status"),
                        // 读取数据库 created_at 列转换后的业务时间并填入当前业务对象。
                        resultSet.getTimestamp("created_at").toInstant(),
                        // 读取数据库 updated_at 列转换后的业务时间并填入当前业务对象。
                        resultSet.getTimestamp("updated_at").toInstant(),
                        // 读取数据库 subtotal 列的商品金额小计并填入当前业务对象。
                        resultSet.getBigDecimal("subtotal"),
                        // 读取数据库 shipping_fee 列的运费金额并填入当前业务对象。
                        resultSet.getBigDecimal("shipping_fee"),
                        // 读取数据库 payable_amount 列的应付金额并填入当前业务对象。
                        resultSet.getBigDecimal("payable_amount")),
                // 在当前参数位置传入按 SQL 占位符顺序排列的绑定参数数组。
                pageArguments.toArray());

        // 准备按订单编号分组的商品明细：批量读取并按订单分组商品明细，供订单分页使用所得结果。
        Map<Long, List<PlacedOrder.Item>> itemsByOrder = loadItemsForOrders(
                // 在当前参数位置传入按声明方法逐项转换rows.stream().map(OrderSummaryRow数据。
                rows.stream().map(OrderSummaryRow::id).toList());
        // 准备商品明细集合：当前业务明细的逐项处理流。
        List<OrderSummary> items = rows.stream()
                // 把上游每项数据转换为当前需要的字段或业务对象。
                .map(row -> new OrderSummary(
                        // 按调用顺序传入当前数据库记录中的记录编号、当前数据库记录中的订单业务号、当前数据库记录中的当前状态、当前数据库记录中的记录创建时间、当前数据库记录中的最近更新时间。
                        row.id(), row.orderNo(), row.status(), row.createdAt(), row.updatedAt(),
                        // 按调用顺序传入当前数据库记录中的商品金额合计、当前数据库记录中的运费金额、当前数据库记录中的应付金额。
                        row.goodsAmount(), row.freightAmount(), row.payAmount(),
                        // 构造当前测试声明的值或参数组合。
                        itemsByOrder.getOrDefault(row.id(), List.of())))
                // 将前面的逐项处理结果收集为列表。
                .toList();
        // 数据库计数为空时按零处理，否则使用实际统计总数。
        long totalElements = total == null ? 0 : total;
        // 按总条数和每页条数向上取整计算总页数，没有订单时总页数为零。
        int totalPages = totalElements == 0 ? 0 : (int) ((totalElements + size - 1) / size);
        // 组装并返回顾客订单分页，含当前页商品摘要总数及总页数。
        return new OrderPage(items, page, size, totalElements, totalPages);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按编号读取当前用户拥有的业务记录。
    public Optional<PlacedOrder> findOwnedById(long userId, long orderId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：订单主表；问号参数由调用处按顺序绑定。
        List<Long> orderIds = jdbcTemplate.queryForList("""
                SELECT id FROM mall_order
                WHERE id = ? AND user_id = ?
                """, Long.class, orderId, userId);
        // 当当前集合或可选结果为空的判断时处理此分支。
        if (orderIds.isEmpty()) {
            // 没有找到符合条件的业务记录，返回空的 Optional 让上层决定缺省值或资源错误。
            return Optional.empty();
        }
        // 返回读取订单主记录并装配地址商品和状态日志所得结果。
        return loadOrder(orderIds.getFirst());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 检查账号当前是否具有顾客下单权限。
    public boolean canCreateOwnOrder(long actorId) {
        // 执行下方实时数据库授权查询，仅明确返回真时允许该业务操作。
        // SQL 查询：用户表、用户角色关联表、角色表、角色权限关联表、权限表；问号参数由调用处按顺序绑定。
        // 根据数据库中仍有效的账号角色和权限判断当前授权。
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='order:create'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 检查账号当前是否具有读取本人订单的权限。
    public boolean canReadOwnOrder(long actorId) {
        // 执行下方实时数据库授权查询，仅明确返回真时允许该业务操作。
        // SQL 查询：用户表、用户角色关联表、角色表、角色权限关联表、权限表；问号参数由调用处按顺序绑定。
        // 根据数据库中仍有效的账号角色和权限判断当前授权。
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='order:read-own'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 锁定有效用户记录，协调同一用户的购物车和下单写入。
    public boolean lockActiveUser(long userId) {
        // 执行参数化数据库操作，并将记录或影响行数转换为方法约定的结果。
        // SQL 查询：用户表；问号参数由调用处按顺序绑定。
        // 对命中记录加行锁，在事务结束前协调并发写入。
        return !jdbcTemplate.queryForList("""
                SELECT id FROM sys_user
                WHERE id = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                FOR UPDATE
                """, Long.class, userId).isEmpty();
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 锁定本人收货地址并读取其版本及密文快照。
    public Optional<CheckoutAddressRevision> lockOwnedAddress(long userId, long addressId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：用户地址表；问号参数由调用处按顺序绑定。
        // 对命中记录加行锁，在事务结束前协调并发写入。
        List<CheckoutAddressRevision> rows = jdbcTemplate.query("""
                SELECT id, updated_at, receiver_cipher, phone_cipher, phone_hash,
                       province_code, city_code, district_code, detail_cipher
                FROM sys_user_address
                WHERE id = ? AND user_id = ? AND deleted_at IS NULL
                FOR UPDATE
                """, (resultSet, rowNumber) -> new CheckoutAddressRevision(
                // 读取数据库 id 列的记录编号并填入当前业务对象。
                resultSet.getLong("id"),
                // 读取数据库 updated_at 列转换后的业务时间并填入当前业务对象。
                resultSet.getTimestamp("updated_at").toInstant(),
                // 读取数据库 receiver_cipher 列的收货人姓名密文并填入当前业务对象。
                resultSet.getBytes("receiver_cipher"),
                // 读取数据库 phone_cipher 列的收货联系电话密文并填入当前业务对象。
                resultSet.getBytes("phone_cipher"),
                // 读取数据库 phone_hash 列的收货联系电话摘要并填入当前业务对象。
                resultSet.getBytes("phone_hash"),
                // 读取数据库 province_code 列的省级区划编码并填入当前业务对象。
                resultSet.getString("province_code"),
                // 读取数据库 city_code 列的市级区划编码并填入当前业务对象。
                resultSet.getString("city_code"),
                // 读取数据库 district_code 列的区县区划编码并填入当前业务对象。
                resultSet.getString("district_code"),
                // 读取数据库 detail_cipher 列的详细地址密文并填入当前业务对象。
                resultSet.getBytes("detail_cipher")), addressId, userId);
        // 有结果时返回第一条记录，查无结果时返回空的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 批量读取规格商品价格可售状态与可用库存。
    public List<SkuSellableFacts> findSkuSellableFacts(List<Long> skuIds) {
        // 准备去重且排序后的规格编号：当前业务明细的逐项处理流。
        List<Long> distinctIds = skuIds.stream().distinct().sorted().toList();
        // 初始化规格当前可售事实，用于按顺序收集本次数据。
        List<SkuSellableFacts> facts = new ArrayList<>();
        // 按固定批量大小遍历规格编号，避免单次 SQL 占位符过多。
        for (int start = 0; start < distinctIds.size(); start += SKU_FACT_BATCH_SIZE) {
            // 向规格当前可售事实收集按单批规格编号读取下单前需要复验的商品事实所得结果。
            facts.addAll(findSkuFactsBatch(distinctIds.subList(
                    // 按调用顺序传入当前规格批次起始位置、在所需数量与当前可用数量中选择较小者。
                    start, Math.min(start + SKU_FACT_BATCH_SIZE, distinctIds.size()))));
        }
        // 返回规格当前可售事实。
        return facts;
    }

    // 按单批规格编号读取下单前需要复验的商品事实。
    private List<SkuSellableFacts> findSkuFactsBatch(List<Long> skuIds) {
        // 准备IN 条件所需的问号占位符：逐项映射业务字段后得到的结果集合。
        String placeholders = skuIds.stream().map(ignored -> "?").collect(Collectors.joining(", "));
        // 执行参数化数据库操作，并将记录或影响行数转换为方法约定的结果。
        // SQL 查询：库存余额表、仓库表、商品媒体关联表、文件对象表、规格商品表、商品表、商品分类表；问号参数由调用处按顺序绑定。
        // 在数据库内限制返回条数或分页范围；按声明的时间编号或仓库规格顺序保持结果与加锁次序稳定。
        return jdbcTemplate.query("""
                SELECT s.id AS sku_id,
                       s.product_id,
                       p.product_no,
                       s.sku_code,
                       p.title,
                       CAST(s.spec_json AS CHAR) AS spec_json,
                       s.sale_price,
                       s.status AS sku_status,
                       s.deleted_at AS sku_deleted_at,
                       p.status AS product_status,
                       p.deleted_at AS product_deleted_at,
                       c.status AS category_status,
                       c.deleted_at AS category_deleted_at,
                       COALESCE((
                         SELECT SUM(i.available_qty)
                         FROM mall_inventory i
                         JOIN mall_warehouse w
                           ON w.id = i.warehouse_id AND w.status = 'ENABLED'
                         WHERE i.sku_id = s.id
                       ), 0) AS available_quantity,
                       (
                         SELECT f.object_key
                         FROM mall_product_media pm
                         JOIN sys_file_object f ON f.id = pm.file_id
                         WHERE pm.product_id = p.id
                           AND pm.media_type = 'IMAGE'
                           AND f.biz_type = 'PRODUCT_MEDIA'
                           AND f.status = 'ACTIVE'
                           AND f.deleted_at IS NULL
                         ORDER BY pm.is_main DESC, pm.sort_order, pm.id
                         LIMIT 1
                       ) AS image_object_key,
                       (
                         SELECT pm.file_id
                         FROM mall_product_media pm
                         JOIN sys_file_object f ON f.id = pm.file_id
                         WHERE pm.product_id = p.id
                           AND pm.media_type = 'IMAGE'
                           AND f.biz_type = 'PRODUCT_MEDIA'
                           AND f.status = 'ACTIVE'
                           AND f.deleted_at IS NULL
                         ORDER BY pm.is_main DESC, pm.sort_order, pm.id
                         LIMIT 1
                       ) AS cover_file_id
                FROM mall_sku s
                JOIN mall_product p ON p.id = s.product_id
                JOIN mall_category c ON c.id = p.category_id
                WHERE s.id IN (%s)
                """.formatted(placeholders), (resultSet, rowNumber) -> {
            // 读取数据库 cover_file_id 列的商品封面文件编号并填入当前业务对象。
            long coverFileId = resultSet.getLong("cover_file_id");
            // 检查上一次 JDBC 数值读取是否为 SQL NULL，避免将空编号误当成零。
            Long nullableCover = resultSet.wasNull() ? null : coverFileId;
            // 读取比较记录各业务字段，字节数组按内容比较所得结果并填入当前业务对象。
            boolean productOnSale = "ON_SALE".equals(resultSet.getString("product_status"))
                    // 读取数据库 product_deleted_at 列转换后的业务时间等于空值并填入当前业务对象。
                    && resultSet.getTimestamp("product_deleted_at") == null
                    // 读取比较记录各业务字段，字节数组按内容比较所得结果并填入当前业务对象。
                    && "ENABLED".equals(resultSet.getString("category_status"))
                    // 读取数据库 category_deleted_at 列转换后的业务时间等于空值并填入当前业务对象。
                    && resultSet.getTimestamp("category_deleted_at") == null;
            // 读取比较记录各业务字段，字节数组按内容比较所得结果并填入当前业务对象。
            boolean skuEnabled = "ENABLED".equals(resultSet.getString("sku_status"))
                    // 读取数据库 sku_deleted_at 列转换后的业务时间等于空值并填入当前业务对象。
                    && resultSet.getTimestamp("sku_deleted_at") == null;
            // 组装并返回下单复验需要的商品规格价格库存与可售事实。
            return new SkuSellableFacts(
                    // 读取数据库 product_id 列的商品编号并填入当前业务对象。
                    resultSet.getLong("product_id"),
                    // 读取数据库 sku_id 列的规格商品编号并填入当前业务对象。
                    resultSet.getLong("sku_id"),
                    // 读取数据库 product_no 列的商品业务号并填入当前业务对象。
                    resultSet.getString("product_no"),
                    // 读取数据库 sku_code 列的规格编码并填入当前业务对象。
                    resultSet.getString("sku_code"),
                    // 读取数据库 title 列的商品标题并填入当前业务对象。
                    resultSet.getString("title"),
                    // 读取数据库 spec_json 列的商品规格 JSON并填入当前业务对象。
                    resultSet.getString("spec_json"),
                    // 读取数据库 image_object_key 列的商品图片对象键并填入当前业务对象。
                    resultSet.getString("image_object_key"),
                    // 在当前参数位置传入可为空的商品封面地址。
                    nullableCover,
                    // 读取数据库 sale_price 列的当前销售价并填入当前业务对象。
                    resultSet.getBigDecimal("sale_price"),
                    // 在当前参数位置传入商品及其分类是否可售。
                    productOnSale,
                    // 在当前参数位置传入规格是否已启用。
                    skuEnabled,
                    // 读取数据库 available_quantity 列的可用库存数量并填入当前业务对象。
                    resultSet.getLong("available_quantity"));
        // 结束当前行映射回调，并按顺序传入本次查询需要的编号绑定参数。
        }, skuIds.toArray());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按规格和仓库顺序锁定可分配的库存记录。
    public List<InventoryRow> lockInventoryRows(List<Long> skuIds) {
        // 当当前集合或可选结果为空的判断时处理此分支。
        if (skuIds.isEmpty()) {
            // 返回构造当前测试声明的值或参数组合所得结果。
            return List.of();
        }
        // 准备IN 条件所需的问号占位符：逐项映射业务字段后得到的结果集合。
        String placeholders = skuIds.stream().map(ignored -> "?").collect(Collectors.joining(", "));
        // 初始化按占位符顺序收集的 SQL 参数，用于按顺序收集本次数据。
        List<Object> args = new ArrayList<>(skuIds);
        // 执行参数化数据库操作，并将记录或影响行数转换为方法约定的结果。
        // SQL 查询：库存余额表、仓库表；问号参数由调用处按顺序绑定。
        // 对命中记录加行锁，在事务结束前协调并发写入；按声明的时间编号或仓库规格顺序保持结果与加锁次序稳定。
        return jdbcTemplate.query("""
                SELECT i.id, i.warehouse_id, i.sku_id, i.on_hand_qty, i.reserved_qty, i.available_qty
                FROM mall_inventory i
                JOIN mall_warehouse w ON w.id = i.warehouse_id AND w.status = 'ENABLED'
                WHERE i.sku_id IN (%s)
                ORDER BY i.warehouse_id, i.sku_id
                FOR UPDATE
                """.formatted(placeholders), args.toArray(), (resultSet, rowNumber) -> new InventoryRow(
                // 读取数据库 id 列的记录编号并填入当前业务对象。
                resultSet.getLong("id"),
                // 读取数据库 warehouse_id 列的仓库编号并填入当前业务对象。
                resultSet.getLong("warehouse_id"),
                // 读取数据库 sku_id 列的规格商品编号并填入当前业务对象。
                resultSet.getLong("sku_id"),
                // 读取数据库 on_hand_qty 列的现存库存数量并填入当前业务对象。
                resultSet.getInt("on_hand_qty"),
                // 读取数据库 reserved_qty 列的预占库存数量并填入当前业务对象。
                resultSet.getInt("reserved_qty"),
                // 读取数据库 available_qty 列的可用库存数量并填入当前业务对象。
                resultSet.getInt("available_qty")));
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 增加库存预占量并推进库存版本。
    public void reserveInventory(long inventoryId, int deltaReserved) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 更新：库存余额表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                UPDATE mall_inventory
                SET reserved_qty = reserved_qty + ?,
                    version = version + 1
                WHERE id = ?
                  AND available_qty >= ?
                """, deltaReserved, inventoryId, deltaReserved), "inventory reserve");
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 写入下单预占库存的审计流水。
    public void insertInventoryLog(InventoryReserveLog log) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 写入：库存变更流水表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_inventory_log
                  (id, warehouse_id, sku_id, order_id, biz_type, idempotency_key,
                   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
                   before_reserved, after_reserved, reason, actor_user_id, trace_id)
                VALUES (?, ?, ?, ?, 'RESERVE', ?, 0, ?, ?, ?, ?, ?, ?, ?, ?)
                """, log.id(), log.warehouseId(), log.skuId(), log.orderId(), log.idempotencyKey(),
                // 按调用顺序传入业务日志记录器中的预占量增减值、业务日志记录器中的变更前现存量、业务日志记录器中的调整后现存量。
                log.deltaReserved(), log.beforeOnHand(), log.afterOnHand(),
                // 按调用顺序传入业务日志记录器中的变更前预占量、业务日志记录器中的变更后预占量、业务日志记录器中的本次操作原因。
                log.beforeReserved(), log.afterReserved(), log.reason(),
                // 按调用顺序传入业务日志记录器中的操作账号编号、业务日志记录器中的本次操作的链路追踪编号。
                log.actorUserId(), log.traceId()), "inventory log");
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 写入待支付订单主记录及幂等请求摘要。
    public void insertOrder(NewOrder order) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 写入：订单主表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_order
                  (id, order_no, user_id, status, subtotal, discount_amount,
                   shipping_fee, payable_amount, paid_amount, idempotency_key,
                   request_hash, preview_token_hash, source, remark)
                VALUES (?, ?, ?, 'PENDING_PAYMENT', ?, 0.00, ?, ?, 0.00, ?, ?, ?, 'WEB', ?)
                """, order.id(), order.orderNo(), order.userId(), order.subtotal(),
                // 按调用顺序传入订单数据中的运费金额、订单数据中的应付金额、订单数据中的防止重复处理的幂等键。
                order.shippingFee(), order.payableAmount(), order.idempotencyKey(),
                // 按调用顺序传入按固定字段顺序序列化请求并计算 SHA-256 幂等摘要所得结果、订单数据中的结算预览凭证摘要、订单数据中的用户订单备注。
                order.requestHash(), order.previewTokenHash(), order.remark()), "order");
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 保存商品价格规格等下单时的明细快照。
    public void insertOrderItem(NewOrderItem item) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 写入：订单商品明细表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_order_item
                  (id, order_id, product_id, sku_id, product_no_snapshot, sku_code_snapshot,
                   title_snapshot, spec_snapshot, image_object_key_snapshot, unit_price,
                   quantity, discount_amount, line_amount)
                VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS JSON), ?, ?, ?, 0.00, ?)
                """, item.id(), item.orderId(), item.productId(), item.skuId(),
                // 按调用顺序传入当前商品明细中的下单时商品编号快照、当前商品明细中的下单时规格编码快照、当前商品明细中的下单时商品标题快照。
                item.productNoSnapshot(), item.skuCodeSnapshot(), item.titleSnapshot(),
                // 按调用顺序传入当前商品明细中的下单时商品规格 JSON 快照、当前商品明细中的下单时图片对象键快照、当前商品明细中的下单单价。
                item.specSnapshotJson(), item.imageObjectKeySnapshot(), item.unitPrice(),
                // 按调用顺序传入当前商品明细中的本行商品数量、当前商品明细中的明细金额。
                item.quantity(), item.lineAmount()), "order item");
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 保存本次下单收货地址的密文快照。
    public void insertOrderAddress(NewOrderAddress address) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 写入：订单地址快照表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_order_address
                  (id, order_id, receiver_cipher, phone_cipher, phone_hash,
                   province_code, city_code, district_code, detail_cipher, snapshot_hash)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, address.id(), address.orderId(), address.receiverCipher(),
                // 按调用顺序传入返回联系电话密文字节副本以保护快照所得结果、返回联系电话摘要副本以保护快照所得结果、收货地址数据中的省级区划编码。
                address.phoneCipher(), address.phoneHash(), address.provinceCode(),
                // 按调用顺序传入收货地址数据中的市级区划编码、收货地址数据中的区县区划编码、返回详细地址密文字节副本以保护快照所得结果。
                address.cityCode(), address.districtCode(), address.detailCipher(),
                // 返回地址快照摘要副本。
                address.snapshotHash()), "order address");
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 保存订单状态变更的审计日志。
    public void insertStatusLog(NewOrderStatusLog statusLog) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 写入：订单状态日志表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_order_status_log
                  (id, order_id, from_status, to_status, actor_user_id, actor_type,
                   accepted, reason, trace_id)
                VALUES (?, ?, NULL, ?, ?, ?, 1, ?, ?)
                """, statusLog.id(), statusLog.orderId(), statusLog.toStatus(),
                // 按调用顺序传入订单状态变更日志中的操作账号编号、订单状态变更日志中的操作主体类型、订单状态变更日志中的本次操作原因。
                statusLog.actorUserId(), statusLog.actorType(), statusLog.reason(),
                // 在当前参数位置传入订单状态变更日志中的本次操作的链路追踪编号。
                statusLog.traceId()), "order status log");
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 将订单创建事件写入事务消息表。
    public void insertOrderCreatedEvent(OrderCreatedEvent event) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 写入：ops_outbox_event；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO ops_outbox_event
                  (id, event_id, aggregate_type, aggregate_id, aggregate_version,
                   event_type, payload_json)
                VALUES (?, ?, 'ORDER', ?, 0, 'ORDER_CREATED', CAST(? AS JSON))
                """, event.id(), event.eventId(), event.orderId(), event.payloadJson()),
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "order created outbox event");
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 移除本次成功下单的勾选购物车条目。
    public void deleteSelectedCartLines(long userId, List<Long> skuIds) {
        // 当当前集合或可选结果为空的判断时处理此分支。
        if (skuIds.isEmpty()) {
            // 本分支已经处理完毕，提前返回以避免再走后续逻辑。
            return;
        }
        // 准备有效购物车编号：执行参数化查询并将每行映射为领域对象所得结果。
        // SQL 查询：购物车主表；问号参数由调用处按顺序绑定。
        Optional<Long> cartId = jdbcTemplate.query("""
                SELECT id FROM mall_cart
                WHERE user_id = ? AND status = 'ACTIVE'
                """, (ResultSet resultSet) -> resultSet.next()
                // 读取构造当前测试声明的值或参数组合所得结果并填入当前业务对象。
                ? Optional.of(resultSet.getLong(1))
                // 按调用顺序传入构造没有商品条目的购物车快照所得结果、用户编号。
                : Optional.empty(), userId);
        // 当当前集合或可选结果为空的判断时处理此分支。
        if (cartId.isEmpty()) {
            // 本分支已经处理完毕，提前返回以避免再走后续逻辑。
            return;
        }
        // 准备IN 条件所需的问号占位符：逐项映射业务字段后得到的结果集合。
        String placeholders = skuIds.stream().map(ignored -> "?").collect(Collectors.joining(", "));
        // 初始化按占位符顺序收集的 SQL 参数，用于按顺序收集本次数据。
        List<Object> args = new ArrayList<>();
        // 按 SQL 占位符出现的顺序绑定测试任务结果或当前键对应的业务值，使筛选值不会改变 SQL 结构。
        args.add(cartId.get());
        // 按 SQL 占位符出现的顺序绑定涉及的规格编号集合，使筛选值不会改变 SQL 结构。
        args.addAll(skuIds);
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 删除：购物车商品表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                DELETE FROM mall_cart_item
                WHERE cart_id = ? AND sku_id IN (%s) AND selected = 1
                """.formatted(placeholders), args.toArray());
    }

    // 读取订单主记录并装配地址商品和状态日志。
    private Optional<PlacedOrder> loadOrder(long orderId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：订单主表；问号参数由调用处按顺序绑定。
        List<PlacedOrder> headers = jdbcTemplate.query("""
                SELECT id, order_no, user_id, status, created_at, updated_at, remark,
                       subtotal, shipping_fee, payable_amount, idempotency_key, request_hash
                FROM mall_order
                WHERE id = ?
                """, (resultSet, rowNumber) -> mapHeader(resultSet), orderId);
        // 当当前集合或可选结果为空的判断时处理此分支。
        if (headers.isEmpty()) {
            // 没有找到符合条件的业务记录，返回空的 Optional 让上层决定缺省值或资源错误。
            return Optional.empty();
        }
        // 准备当前订单仓库分组头：查询结果的第一条匹配记录。
        PlacedOrder header = headers.getFirst();
        // 准备收货地址数据：加载订单固化的收货地址密文快照所得结果。
        OrderAddressCiphers address = loadAddress(orderId);
        // 准备商品明细集合：加载订单下单时保存的商品明细快照所得结果。
        List<PlacedOrder.Item> items = loadItems(orderId);
        // 准备订单状态时间线：按发生顺序读取订单状态日志所得结果。
        List<PlacedOrder.StatusEvent> timeline = loadTimeline(orderId);
        // 返回构造当前测试声明的值或参数组合所得结果。
        return Optional.of(new PlacedOrder(
                // 在当前参数位置传入当前订单仓库分组头中的记录编号。
                header.id(),
                // 在当前参数位置传入当前订单仓库分组头中的订单业务号。
                header.orderNo(),
                // 在当前参数位置传入当前订单仓库分组头中的用户编号。
                header.userId(),
                // 在当前参数位置传入当前订单仓库分组头中的当前状态。
                header.status(),
                // 在当前参数位置传入当前订单仓库分组头中的记录创建时间。
                header.createdAt(),
                // 在当前参数位置传入当前订单仓库分组头中的最近更新时间。
                header.updatedAt(),
                // 在当前参数位置传入当前订单仓库分组头中的用户订单备注。
                header.remark(),
                // 在当前参数位置传入当前订单仓库分组头中的商品金额合计。
                header.goodsAmount(),
                // 在当前参数位置传入当前订单仓库分组头中的运费金额。
                header.freightAmount(),
                // 在当前参数位置传入当前订单仓库分组头中的应付金额。
                header.payAmount(),
                // 在当前参数位置传入当前订单仓库分组头中的防止重复处理的幂等键。
                header.idempotencyKey(),
                // 按固定字段顺序序列化请求并计算 SHA-256 幂等摘要。
                header.requestHash(),
                // 在当前参数位置传入收货地址数据。
                address,
                // 在当前参数位置传入商品明细集合。
                items,
                // 在当前参数位置传入订单状态时间线。
                timeline));
    }

    // 把订单主记录连同地址商品和时间线装配为已下单对象。
    private PlacedOrder mapHeader(ResultSet resultSet) throws SQLException {
        // 组装并返回汇总已下单的主信息商品地址与状态时间线，并保护可变数组和列表。
        return new PlacedOrder(
                // 读取数据库 id 列的记录编号并填入当前业务对象。
                resultSet.getLong("id"),
                // 读取数据库 order_no 列的订单业务号并填入当前业务对象。
                resultSet.getString("order_no"),
                // 读取数据库 user_id 列的用户编号并填入当前业务对象。
                resultSet.getLong("user_id"),
                // 读取数据库 status 列的当前状态并填入当前业务对象。
                resultSet.getString("status"),
                // 读取数据库 created_at 列转换后的业务时间并填入当前业务对象。
                resultSet.getTimestamp("created_at").toInstant(),
                // 读取数据库 updated_at 列转换后的业务时间并填入当前业务对象。
                resultSet.getTimestamp("updated_at").toInstant(),
                // 读取数据库 remark 列的用户订单备注并填入当前业务对象。
                resultSet.getString("remark"),
                // 读取数据库 subtotal 列的商品金额小计并填入当前业务对象。
                resultSet.getBigDecimal("subtotal"),
                // 读取数据库 shipping_fee 列的运费金额并填入当前业务对象。
                resultSet.getBigDecimal("shipping_fee"),
                // 读取数据库 payable_amount 列的应付金额并填入当前业务对象。
                resultSet.getBigDecimal("payable_amount"),
                // 读取数据库 idempotency_key 列的防止重复处理的幂等键并填入当前业务对象。
                resultSet.getString("idempotency_key"),
                // 读取数据库 request_hash 列的用于比较幂等请求的摘要并填入当前业务对象。
                resultSet.getBytes("request_hash"),
                // 在此参数位置构造封装订单固化的收货地址密文和摘要，以字节副本保护快照不被外部修改。
                new OrderAddressCiphers(
                        // 在此参数位置构造固定长度字节数组，存放随机凭证原料或测试密文。
                        new byte[0], new byte[0], new byte[0], "", "", "", new byte[0], new byte[0]),
                // 为此样本传入空明细附件或事件列表，保持该测试关注的业务边界。
                List.of(),
                // 为此样本传入空明细附件或事件列表，保持该测试关注的业务边界。
                List.of());
    }

    // 加载订单固化的收货地址密文快照。
    private OrderAddressCiphers loadAddress(long orderId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：订单地址快照表；问号参数由调用处按顺序绑定。
        List<OrderAddressCiphers> rows = jdbcTemplate.query("""
                SELECT receiver_cipher, phone_cipher, phone_hash, province_code, city_code,
                       district_code, detail_cipher, snapshot_hash
                FROM mall_order_address
                WHERE order_id = ?
                """, (resultSet, rowNumber) -> new OrderAddressCiphers(
                // 读取数据库 receiver_cipher 列的收货人姓名密文并填入当前业务对象。
                resultSet.getBytes("receiver_cipher"),
                // 读取数据库 phone_cipher 列的收货联系电话密文并填入当前业务对象。
                resultSet.getBytes("phone_cipher"),
                // 读取数据库 phone_hash 列的收货联系电话摘要并填入当前业务对象。
                resultSet.getBytes("phone_hash"),
                // 读取数据库 province_code 列的省级区划编码并填入当前业务对象。
                resultSet.getString("province_code"),
                // 读取数据库 city_code 列的市级区划编码并填入当前业务对象。
                resultSet.getString("city_code"),
                // 读取数据库 district_code 列的区县区划编码并填入当前业务对象。
                resultSet.getString("district_code"),
                // 读取数据库 detail_cipher 列的详细地址密文并填入当前业务对象。
                resultSet.getBytes("detail_cipher"),
                // 读取数据库 snapshot_hash 列的地址快照摘要并填入当前业务对象。
                resultSet.getBytes("snapshot_hash")), orderId);
        // 当当前集合或可选结果为空的判断时处理此分支。
        if (rows.isEmpty()) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("Order address snapshot is missing for order " + orderId);
        }
        // 返回查询结果的第一条匹配记录。
        return rows.getFirst();
    }

    // 加载订单下单时保存的商品明细快照。
    private List<PlacedOrder.Item> loadItems(long orderId) {
        // 返回批量读取并按订单分组商品明细，供订单分页使用所得结果。
        return loadItemsForOrders(List.of(orderId)).getOrDefault(orderId, List.of());
    }

    // 批量读取并按订单分组商品明细，供订单分页使用。
    private Map<Long, List<PlacedOrder.Item>> loadItemsForOrders(List<Long> orderIds) {
        // 当当前集合或可选结果为空的判断时处理此分支。
        if (orderIds.isEmpty()) {
            // 返回构造当前测试声明的值或参数组合所得结果。
            return Map.of();
        }
        // 准备IN 条件所需的问号占位符：逐项映射业务字段后得到的结果集合。
        String placeholders = orderIds.stream().map(ignored -> "?").collect(Collectors.joining(", "));
        // 初始化按订单编号分组的商品明细，用于按业务键快速定位数据。
        Map<Long, List<PlacedOrder.Item>> itemsByOrder = new HashMap<>();
        // 执行参数化查询并将每行映射为领域对象。
        // SQL 查询：文件对象表、订单商品明细表；问号参数由调用处按顺序绑定。
        // 在数据库内限制返回条数或分页范围；按声明的时间编号或仓库规格顺序保持结果与加锁次序稳定。
        jdbcTemplate.query("""
                SELECT order_id, product_id, sku_id, title_snapshot, image_object_key_snapshot,
                       CAST(spec_snapshot AS CHAR) AS spec_snapshot, unit_price, quantity, line_amount,
                       (
                         SELECT f.id
                         FROM sys_file_object f
                         WHERE f.object_key = oi.image_object_key_snapshot
                           AND f.deleted_at IS NULL
                         ORDER BY f.id
                         LIMIT 1
                       ) AS cover_file_id
                FROM mall_order_item oi
                WHERE order_id IN (%s)
                ORDER BY order_id, id
                """.formatted(placeholders),
                // 声明逐行读取或批量写入回调，把当前行字段映射到业务对象或 SQL 参数。
                resultSet -> {
            // 读取数据库 cover_file_id 列的商品封面文件编号并填入当前业务对象。
            long coverFileId = resultSet.getLong("cover_file_id");
            // 检查上一次 JDBC 数值读取是否为 SQL NULL，避免将空编号误当成零。
            String cover = resultSet.wasNull()
                    // 按当前表达式继续组合固定文本“”。
                    ? ""
                    // 按当前表达式继续组合统一 API 路径前缀加固定文本“/files/”加编号的无符号文本，避免前端直接接收大整数加固定文本“/content”。
                    : ApiPaths.BASE + "/files/" + Long.toUnsignedString(coverFileId) + "/content";
            // 创建当前商品明细：封装当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
            PlacedOrder.Item item = new PlacedOrder.Item(
                    // 读取数据库 product_id 列的商品编号并填入当前业务对象。
                    resultSet.getLong("product_id"),
                    // 读取数据库 sku_id 列的规格商品编号并填入当前业务对象。
                    resultSet.getLong("sku_id"),
                    // 读取数据库 title_snapshot 列的下单时商品标题快照并填入当前业务对象。
                    resultSet.getString("title_snapshot"),
                    // 在当前参数位置传入商品封面地址。
                    cover,
                    // 读取把规格 JSON 转成页面可读的规格说明所得结果并填入当前业务对象。
                    specsText(resultSet.getString("spec_snapshot")),
                    // 读取数据库 unit_price 列的下单单价并填入当前业务对象。
                    resultSet.getBigDecimal("unit_price"),
                    // 读取数据库 quantity 列的本行商品数量并填入当前业务对象。
                    resultSet.getInt("quantity"),
                    // 读取数据库 line_amount 列的明细金额并填入当前业务对象。
                    resultSet.getBigDecimal("line_amount"));
            // 读取数据库 order_id 列的订单编号并填入当前业务对象。
            itemsByOrder.computeIfAbsent(resultSet.getLong("order_id"), ignored -> new ArrayList<>())
                    // 收集本次逐项处理的业务结果。
                    .add(item);
        // 结束当前行映射回调，并按顺序传入本次查询需要的编号绑定参数。
        }, orderIds.toArray());
        // 返回按订单编号分组的商品明细。
        return itemsByOrder;
    }

    // 封装分页订单主信息金额与时间的数据库中间记录。
    private record OrderSummaryRow(
            // 声明记录编号。
            long id,
            // 声明订单业务号。
            String orderNo,
            // 声明当前状态。
            String status,
            // 声明记录创建时间。
            java.time.Instant createdAt,
            // 声明最近更新时间。
            java.time.Instant updatedAt,
            // 声明商品金额合计。
            BigDecimal goodsAmount,
            // 声明运费金额。
            BigDecimal freightAmount,
            // 声明应付金额。
            BigDecimal payAmount) {
    }

    // 按发生顺序读取订单状态日志。
    private List<PlacedOrder.StatusEvent> loadTimeline(long orderId) {
        // 执行参数化数据库操作，并将记录或影响行数转换为方法约定的结果。
        // SQL 查询：订单状态日志表；问号参数由调用处按顺序绑定。
        // 按声明的时间编号或仓库规格顺序保持结果与加锁次序稳定。
        return jdbcTemplate.query("""
                SELECT to_status, actor_type, created_at
                FROM mall_order_status_log
                WHERE order_id = ? AND accepted = 1
                ORDER BY created_at, id
                """, (resultSet, rowNumber) -> {
            // 读取数据库 to_status 列的迁移后状态并填入当前业务对象。
            String status = resultSet.getString("to_status");
            // 组装并返回事件状态发生时间与展示说明，供时间线逐项展示。
            return new PlacedOrder.StatusEvent(
                    // 在当前参数位置传入当前状态。
                    status,
                    // 为订单状态选择页面显示文案。
                    timelineLabel(status),
                    // 读取数据库 created_at 列转换后的业务时间并填入当前业务对象。
                    resultSet.getTimestamp("created_at").toInstant(),
                    // 读取数据库 actor_type 列的操作主体类型并填入当前业务对象。
                    resultSet.getString("actor_type"));
        // 结束当前行映射回调，并按顺序传入本次查询需要的编号绑定参数。
        }, orderId);
    }

    // 把规格 JSON 转成页面可读的规格说明。
    private String specsText(String specJson) {
        // 当商品规格 JSON等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (specJson == null || specJson.isBlank()) {
            // 返回固定文本“”。
            return "";
        }
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备解析后的规格 JSON 节点：把规格 JSON 解析为便于遍历的节点树所得结果。
            JsonNode node = objectMapper.readTree(specJson);
            // 规格 JSON 不是对象时不尝试遍历属性，使用当前方法的缺省展示结果。
            if (!node.isObject()) {
                // 返回固定文本“”。
                return "";
            }
            // 初始化商品规格键值集合，用于按写入顺序保存业务数据。
            Map<String, String> specs = new LinkedHashMap<>();
            // 遍历规格 JSON 的每个属性，将键值转换为可展示的规格文本。
            node.fields().forEachRemaining(entry ->
                    // 把测试 JSON 节点读取为文本。
                    specs.put(entry.getKey(), entry.getValue().asText("")));
            // 返回逐个取得映射中的业务键与对应数量所得结果。
            return specs.entrySet().stream()
                    // 把上游每项数据转换为当前需要的字段或业务对象。
                    .map(entry -> entry.getKey() + ": " + entry.getValue())
                    // 在当前参数位置传入按声明的分隔符连接规格值或受控 SQL 条件。
                    .collect(Collectors.joining(" / "));
        // 捕获 Exception exception，按该业务入口的失败语义处理。
        } catch (Exception exception) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("Stored order item specs are invalid JSON.", exception);
        }
    }

    // 为订单状态选择页面显示文案。
    private static String timelineLabel(String status) {
        // 当比较记录各业务字段，字节数组按内容比较所得结果时处理此分支。
        if (PENDING_PAYMENT.equals(status)) {
            // 返回待支付状态的页面说明。
            return PENDING_PAYMENT_LABEL;
        }
        // 返回当前状态。
        return status;
    }

    // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
    private void requireSingleRow(int affectedRows, String operation) {
        // 当SQL 实际影响行数不等于1 这一固定数值时处理此分支。
        if (affectedRows != 1) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("Expected one row while writing " + operation);
        }
    }
}
