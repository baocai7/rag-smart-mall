// 本文件属于交易模块的数据库和 Redis 等外部适配包。
package com.example.smartmall.trade.infrastructure;

// 引入 CartItemValidity，用于列出购物车行有效下架规格禁用缺货和库存不足等判定结果。
import com.example.smartmall.trade.domain.CartItemValidity;
// 引入 CartLine，用于保存购物车行的商品展示数据购买数量实时价格库存与有效性。
import com.example.smartmall.trade.domain.CartLine;
// 引入 CartRepository，用于定义有效购物车和条目写入、实时商品库存查询以及顾客权限校验的数据访问契约。
import com.example.smartmall.trade.domain.CartRepository;
// 引入 CartSkuAvailability，用于封装购物车写入前检查的商品规格可售状态与当前可用数量。
import com.example.smartmall.trade.domain.CartSkuAvailability;
// 引入 CartSnapshot，用于保存购物车商品行及重新汇总后的数量金额和勾选状态。
import com.example.smartmall.trade.domain.CartSnapshot;
// 使用 JsonNode 解析或生成 JSON 数据。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 ObjectMapper，用于将快照事件或测试载荷转换为 JSON 的工具。
import com.fasterxml.jackson.databind.ObjectMapper;
// 使用 ResultSet 读取数据库列或转换数据库时间。
import java.sql.ResultSet;
// 使用 SQLException 读取数据库列或转换数据库时间。
import java.sql.SQLException;
// 使用 LinkedHashMap 保存集合可选结果或处理编码。
import java.util.LinkedHashMap;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Map 保存集合可选结果或处理编码。
import java.util.Map;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 OptionalInt 保存集合可选结果或处理编码。
import java.util.OptionalInt;
// 使用 OptionalLong 保存集合可选结果或处理编码。
import java.util.OptionalLong;
// 使用 JdbcTemplate 执行参数化 SQL 或映射查询结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Repository;

// 注册数据库访问适配器，便于注入及异常转换。
@Repository
// 通过 JDBC 参数化 SQL 实现有效购物车和条目写入、实时商品库存查询以及顾客权限校验。
public class JdbcCartRepository implements CartRepository {

    // 保存JDBC 参数化查询与写入入口依赖或数据，供本类方法复用。
    private final JdbcTemplate jdbcTemplate;
    // 保存JSON 序列化与反序列化工具依赖或数据，供本类方法复用。
    private final ObjectMapper objectMapper;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public JdbcCartRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        // 保存构造注入的JDBC 参数化查询与写入入口，供后续业务步骤复用。
        this.jdbcTemplate = jdbcTemplate;
        // 保存构造注入的JSON 序列化与反序列化工具，供后续业务步骤复用。
        this.objectMapper = objectMapper;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 检查账号当前是否具有顾客购物车权限。
    public boolean canAccessOwnCart(long actorId) {
        // 执行下方实时数据库授权查询，仅明确返回真时允许该业务操作。
        // SQL 查询：用户表、用户角色关联表、角色表、角色权限关联表、权限表；问号参数由调用处按顺序绑定。
        // 根据数据库中仍有效的账号角色和权限判断当前授权。
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='cart:manage-own'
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
    // 查找该用户当前有效购物车的编号。
    public OptionalLong findActiveCartId(long userId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：购物车主表；问号参数由调用处按顺序绑定。
        List<Long> rows = jdbcTemplate.queryForList("""
                SELECT id FROM mall_cart
                WHERE user_id = ? AND status = 'ACTIVE'
                """, Long.class, userId);
        // 返回集合是否为空的判断结果。
        return rows.isEmpty() ? OptionalLong.empty() : OptionalLong.of(rows.getFirst());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 为用户创建有效购物车主记录。
    public void createActiveCart(long cartId, long userId) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 写入：购物车主表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_cart (id, user_id, status)
                VALUES (?, ?, 'ACTIVE')
                """, cartId, userId), "active cart");
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 读取规格当前可售状态与启用仓库中的可用库存。
    public Optional<CartSkuAvailability> findSkuAvailability(long skuId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：库存余额表、仓库表、规格商品表、商品表、商品分类表；问号参数由调用处按顺序绑定。
        List<CartSkuAvailability> rows = jdbcTemplate.query("""
                SELECT s.id,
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
                       ), 0) AS available_quantity
                FROM mall_sku s
                JOIN mall_product p ON p.id = s.product_id
                JOIN mall_category c ON c.id = p.category_id
                WHERE s.id = ?
                """, (resultSet, rowNumber) -> new CartSkuAvailability(
                // 读取数据库 id 列的记录编号并填入当前业务对象。
                resultSet.getLong("id"),
                // 读取数据库 sale_price 列的当前销售价并填入当前业务对象。
                resultSet.getBigDecimal("sale_price"),
                // 读取数据库 available_quantity 列的可用库存数量并填入当前业务对象。
                resultSet.getLong("available_quantity"),
                // 检查商品和所属分类均未删除且处于可售状态。
                isProductSellable(resultSet),
                // 检查规格未删除且已启用。
                isSkuEnabled(resultSet)), skuId);
        // 有结果时返回第一条记录，查无结果时返回空的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 锁定购物车商品条目并读取当前数量。
    public OptionalInt lockItemQuantity(long cartId, long skuId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：购物车商品表；问号参数由调用处按顺序绑定。
        // 对命中记录加行锁，在事务结束前协调并发写入。
        List<Integer> rows = jdbcTemplate.queryForList("""
                SELECT quantity FROM mall_cart_item
                WHERE cart_id = ? AND sku_id = ?
                FOR UPDATE
                """, Integer.class, cartId, skuId);
        // 返回集合是否为空的判断结果。
        return rows.isEmpty() ? OptionalInt.empty() : OptionalInt.of(rows.getFirst());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 新建购物车商品条目。
    public void createItem(long itemId, long cartId, long skuId, int quantity) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 写入：购物车商品表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_cart_item
                  (id, cart_id, sku_id, quantity, selected)
                VALUES (?, ?, ?, ?, 1)
                """, itemId, cartId, skuId, quantity), "cart item");
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 修改购物车商品数量。
    public void updateItemQuantity(long cartId, long skuId, int quantity) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 更新：购物车商品表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                UPDATE mall_cart_item
                SET quantity = ?, version = version + 1
                WHERE cart_id = ? AND sku_id = ?
                """, quantity, cartId, skuId), "cart item quantity");
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 修改购物车商品是否勾选。
    public void updateItemSelection(long cartId, long skuId, boolean selected) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 更新：购物车商品表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                UPDATE mall_cart_item
                SET selected = ?, version = version + 1
                WHERE cart_id = ? AND sku_id = ?
                """, selected, cartId, skuId), "cart item selection");
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 删除指定购物车商品条目。
    public void deleteItem(long cartId, long skuId) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 删除：购物车商品表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                DELETE FROM mall_cart_item
                WHERE cart_id = ? AND sku_id = ?
                """, cartId, skuId), "cart item deletion");
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 读取有效购物车并重新计算商品有效性和金额。
    public CartSnapshot findActiveCart(long userId) {
        // 准备有效购物车编号：查找该用户当前有效购物车的编号所得结果。
        OptionalLong cartId = findActiveCartId(userId);
        // 当当前集合或可选结果为空的判断时处理此分支。
        if (cartId.isEmpty()) {
            // 返回构造没有商品条目的购物车快照所得结果。
            return CartSnapshot.empty();
        }
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：库存余额表、仓库表、商品媒体关联表、文件对象表、mall_sku_spec、mall_attribute、购物车商品表、规格商品表、商品表、商品分类表；问号参数由调用处按顺序绑定。
        // 在数据库内限制返回条数或分页范围；按声明的时间编号或仓库规格顺序保持结果与加锁次序稳定。
        List<CartLine> lines = jdbcTemplate.query("""
                SELECT s.product_id,
                       ci.sku_id,
                       p.title,
                       s.sku_code,
                       s.sale_price,
                       ci.quantity,
                       ci.selected,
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
                       CASE WHEN p.status = 'ON_SALE' AND p.deleted_at IS NULL THEN (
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
                       ) END AS cover_file_id,
                       COALESCE((
                         SELECT JSON_OBJECTAGG(a.name, ss.value_text)
                         FROM mall_sku_spec ss
                         JOIN mall_attribute a ON a.id = ss.attribute_id
                         WHERE ss.sku_id = s.id
                       ), JSON_OBJECT()) AS specs_json
                FROM mall_cart_item ci
                JOIN mall_sku s ON s.id = ci.sku_id
                JOIN mall_product p ON p.id = s.product_id
                JOIN mall_category c ON c.id = p.category_id
                WHERE ci.cart_id = ?
                ORDER BY ci.updated_at DESC, ci.id DESC
                """, (resultSet, rowNumber) -> toLine(resultSet), cartId.getAsLong());
        // 组装并返回保存购物车商品行及重新汇总后的数量金额和勾选状态。
        return new CartSnapshot(lines);
    }

    // 装配购物车商品信息并按实时价格库存计算有效性。
    private CartLine toLine(ResultSet resultSet) throws SQLException {
        // 读取数据库 available_quantity 列的可用库存数量并填入当前业务对象。
        long availableQuantity = resultSet.getLong("available_quantity");
        // 读取数据库 quantity 列的本行商品数量并填入当前业务对象。
        int quantity = resultSet.getInt("quantity");
        // 读取数据库 cover_file_id 列的商品封面文件编号并填入当前业务对象。
        long coverFileId = resultSet.getLong("cover_file_id");
        // 检查上一次 JDBC 数值读取是否为 SQL NULL，避免将空编号误当成零。
        Long nullableCoverFileId = resultSet.wasNull() ? null : coverFileId;
        // 组装并返回保存购物车行的商品展示数据购买数量实时价格库存与有效性。
        return new CartLine(
                // 读取数据库 product_id 列的商品编号并填入当前业务对象。
                resultSet.getLong("product_id"),
                // 读取数据库 sku_id 列的规格商品编号并填入当前业务对象。
                resultSet.getLong("sku_id"),
                // 读取数据库 title 列的商品标题并填入当前业务对象。
                resultSet.getString("title"),
                // 读取数据库 sku_code 列的规格编码并填入当前业务对象。
                resultSet.getString("sku_code"),
                // 读取将规格 JSON 转为购物车展示的键值结构所得结果并填入当前业务对象。
                parseSpecs(resultSet.getString("specs_json")),
                // 在当前参数位置传入可为空的商品封面文件编号。
                nullableCoverFileId,
                // 在当前参数位置传入本行商品数量。
                quantity,
                // 读取数据库 selected 列的是否勾选结算并填入当前业务对象。
                resultSet.getBoolean("selected"),
                // 读取数据库 sale_price 列的当前销售价并填入当前业务对象。
                resultSet.getBigDecimal("sale_price"),
                // 在当前参数位置传入可用库存数量。
                availableQuantity,
                // 按商品规格与库存状态确定购物车行失效原因。
                validity(resultSet, quantity, availableQuantity));
    }

    // 按商品规格与库存状态确定购物车行失效原因。
    private CartItemValidity validity(
            // 声明数据库结果行。
            ResultSet resultSet,
            // 声明本行商品数量。
            int quantity,
            // 声明可用库存数量。
            long availableQuantity) throws SQLException {
        // 当检查商品和所属分类均未删除且处于可售状态所得结果时处理此分支。
        if (!isProductSellable(resultSet)) {
            // 返回商品已下架或其分类不可售。
            return CartItemValidity.PRODUCT_OFF_SALE;
        }
        // 当检查规格未删除且已启用所得结果时处理此分支。
        if (!isSkuEnabled(resultSet)) {
            // 返回规格未启用或已删除。
            return CartItemValidity.SKU_DISABLED;
        }
        // 当可用库存数量等于0 这一固定数值时处理此分支。
        if (availableQuantity == 0) {
            // 返回可用库存为零。
            return CartItemValidity.OUT_OF_STOCK;
        }
        // 当可用库存数量小于本行商品数量时处理此分支。
        if (availableQuantity < quantity) {
            // 返回购买数量超过可用库存。
            return CartItemValidity.INSUFFICIENT_STOCK;
        }
        // 返回商品行可正常结算。
        return CartItemValidity.VALID;
    }

    // 检查商品和所属分类均未删除且处于可售状态。
    private boolean isProductSellable(ResultSet resultSet) throws SQLException {
        // 返回比较记录各业务字段，字节数组按内容比较所得结果。
        return "ON_SALE".equals(resultSet.getString("product_status"))
                // 读取数据库 product_deleted_at 列转换后的业务时间等于空值并填入当前业务对象。
                && resultSet.getTimestamp("product_deleted_at") == null
                // 读取比较记录各业务字段，字节数组按内容比较所得结果并填入当前业务对象。
                && "ENABLED".equals(resultSet.getString("category_status"))
                // 读取数据库 category_deleted_at 列转换后的业务时间等于空值并填入当前业务对象。
                && resultSet.getTimestamp("category_deleted_at") == null;
    }

    // 检查规格未删除且已启用。
    private boolean isSkuEnabled(ResultSet resultSet) throws SQLException {
        // 返回比较记录各业务字段，字节数组按内容比较所得结果。
        return "ENABLED".equals(resultSet.getString("sku_status"))
                // 读取数据库 sku_deleted_at 列转换后的业务时间等于空值并填入当前业务对象。
                && resultSet.getTimestamp("sku_deleted_at") == null;
    }

    // 将规格 JSON 转为购物车展示的键值结构。
    private Map<String, String> parseSpecs(String json) {
        // 当json等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (json == null || json.isBlank()) {
            // 返回构造当前测试声明的值或参数组合所得结果。
            return Map.of();
        }
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备解析后的规格 JSON 节点：把规格 JSON 解析为便于遍历的节点树所得结果。
            JsonNode node = objectMapper.readTree(json);
            // 规格 JSON 不是对象时不尝试遍历属性，使用当前方法的缺省展示结果。
            if (!node.isObject()) {
                // 返回构造当前测试声明的值或参数组合所得结果。
                return Map.of();
            }
            // 初始化本次处理结果，用于按写入顺序保存业务数据。
            Map<String, String> result = new LinkedHashMap<>();
            // 遍历规格 JSON 的每个属性，将键值转换为可展示的规格文本。
            node.fields().forEachRemaining(entry ->
                    // 把测试 JSON 节点读取为文本。
                    result.put(entry.getKey(), entry.getValue().asText("")));
            // 返回本次处理结果。
            return result;
        // 捕获 Exception exception，按该业务入口的失败语义处理。
        } catch (Exception exception) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("Stored SKU specs are invalid JSON.", exception);
        }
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
