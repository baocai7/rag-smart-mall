// 本文件属于履约模块的数据库和 Redis 等外部适配包。
package com.example.smartmall.fulfillment.infrastructure;

// 引入 FulfillmentReadRepository，用于定义授权仓库列表、库存余额和库存流水分页查询的数据访问契约。
import com.example.smartmall.fulfillment.domain.FulfillmentReadRepository;
// 引入 InventoryBalance，用于封装库存余额以及仓库商品规格的展示信息。
import com.example.smartmall.fulfillment.domain.InventoryBalance;
// 引入 InventoryBalancePage，用于封装库存余额列表及分页总数。
import com.example.smartmall.fulfillment.domain.InventoryBalancePage;
// 引入 InventoryLedgerEntry，用于封装一笔库存变更的业务原因数量前后值操作者和时间。
import com.example.smartmall.fulfillment.domain.InventoryLedgerEntry;
// 引入 InventoryLedgerPage，用于封装指定库存余额的流水列表及分页总数。
import com.example.smartmall.fulfillment.domain.InventoryLedgerPage;
// 引入 InventorySearchQuery，用于封装库存列表使用的仓库规格关键字与分页条件。
import com.example.smartmall.fulfillment.domain.InventorySearchQuery;
// 引入 WarehouseAccessScope，用于表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
// 引入 WarehouseSummary，用于封装仓库编码名称区域及启用状态。
import com.example.smartmall.fulfillment.domain.WarehouseSummary;
// 使用 ResultSet 读取数据库列或转换数据库时间。
import java.sql.ResultSet;
// 使用 SQLException 读取数据库列或转换数据库时间。
import java.sql.SQLException;
// 引入 ArrayList，用于按顺序收集测试请求或业务明细的列表。
import java.util.ArrayList;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 JdbcTemplate 执行参数化 SQL 或映射查询结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Repository;

// 注册数据库访问适配器，便于注入及异常转换。
@Repository
// 通过 JDBC 参数化 SQL 实现授权仓库列表、库存余额和库存流水分页查询。
public class JdbcFulfillmentReadRepository implements FulfillmentReadRepository {

    // 准备库存查询复用的表关联与基础过滤条件：下方参数化 SQL 的查询或写入结果。
    // SQL 查询：库存余额表、仓库表、规格商品表、商品表；问号参数由调用处按顺序绑定。
    private static final String INVENTORY_FROM = """
            FROM mall_inventory i
            JOIN mall_warehouse w ON w.id = i.warehouse_id
            JOIN mall_sku s ON s.id = i.sku_id AND s.deleted_at IS NULL
            JOIN mall_product p ON p.id = s.product_id AND p.deleted_at IS NULL
            WHERE 1 = 1
            """;

    // 保存JDBC 参数化查询与写入入口依赖或数据，供本类方法复用。
    private final JdbcTemplate jdbcTemplate;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public JdbcFulfillmentReadRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造注入的JDBC 参数化查询与写入入口，供后续业务步骤复用。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按当前仓库访问范围读取仓库列表。
    public List<WarehouseSummary> findWarehouses(WarehouseAccessScope scope) {
        // 准备仓库范围限制 SQL 片段：按“本次鉴权得到的仓库访问范围中的是否允许访问全部仓库”选择固定文本“”或下方参数化 SQL 的查询或写入结果。
        // SQL 查询：用户仓库分配表；问号参数由调用处按顺序绑定。
        // 普通账号仅匹配其当前分配的仓库。
        String scopeSql = scope.allWarehouses() ? "" : """
                WHERE EXISTS (
                  SELECT 1
                  FROM sys_user_warehouse uw
                  WHERE uw.user_id = ? AND uw.warehouse_id = w.id
                )
                """;
        // 准备按占位符顺序收集的 SQL 参数：本次鉴权得到的仓库访问范围中的是否允许访问全部仓库。
        Object[] arguments = scope.allWarehouses()
                // 按当前表达式继续组合当前查询所需的绑定参数数组。
                ? new Object[0] : new Object[] {scope.userId()};
        // 执行参数化数据库操作，并将记录或影响行数转换为方法约定的结果。
        // SQL 查询：仓库表；问号参数由调用处按顺序绑定。
        return jdbcTemplate.query("""
                SELECT w.id, w.warehouse_code, w.name, w.region_code, w.status
                FROM mall_warehouse w
                """ + scopeSql + " ORDER BY w.name, w.id",
                // 声明逐行读取或批量写入回调，把当前行字段映射到业务对象或 SQL 参数。
                (resultSet, rowNumber) -> new WarehouseSummary(
                        // 读取数据库 id 列的记录编号并填入当前业务对象。
                        resultSet.getLong("id"),
                        // 读取数据库 warehouse_code 列的仓库编码并填入当前业务对象。
                        resultSet.getString("warehouse_code"),
                        // 读取数据库 name 列的名称并填入当前业务对象。
                        resultSet.getString("name"),
                        // 读取数据库 region_code 列的仓库区域编码并填入当前业务对象。
                        resultSet.getString("region_code"),
                        // 读取数据库 status 列的当前状态并填入当前业务对象。
                        resultSet.getString("status")),
                // 在当前参数位置传入按占位符顺序收集的 SQL 参数。
                arguments);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按仓库范围和筛选条件分页读取库存余额。
    public InventoryBalancePage findInventory(
            // 按调用顺序传入本次鉴权得到的仓库访问范围、已解析的仓储查询条件。
            WarehouseAccessScope scope, InventorySearchQuery query) {
        // 准备动态 SQL 条件与绑定参数：拼接库存筛选条件并绑定搜索关键字所得结果。
        SqlFilter filter = inventoryFilter(scope, query);
        // 准备符合筛选条件的总数：参数化 SQL 返回的单值查询结果。
        Long total = jdbcTemplate.queryForObject(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT COUNT(*) " + INVENTORY_FROM + filter.sql(),
                // 在当前参数位置传入Long 类型标记。
                Long.class,
                // 在当前参数位置传入按 SQL 占位符顺序排列的绑定参数数组。
                filter.arguments().toArray());

        // 初始化按占位符顺序收集的 SQL 参数，用于按顺序收集本次数据。
        List<Object> arguments = new ArrayList<>(filter.arguments());
        // 按 SQL 占位符出现的顺序绑定已解析的仓储查询条件中的每页条数，使筛选值不会改变 SQL 结构。
        arguments.add(query.size());
        // 按 SQL 占位符出现的顺序绑定long) (query中的请求页码减由已解析的仓储查询条件、每页条数组成的当前调用数据，使筛选值不会改变 SQL 结构。
        arguments.add((long) (query.page() - 1) * query.size());
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：拼接当前查询所需的条件或选择列；问号参数由调用处按顺序绑定。
        List<InventoryBalance> items = jdbcTemplate.query("""
                SELECT i.id,
                       i.warehouse_id,
                       w.warehouse_code,
                       w.name AS warehouse_name,
                       w.status AS warehouse_status,
                       i.sku_id,
                       s.sku_code,
                       s.status AS sku_status,
                       s.product_id,
                       p.product_no,
                       p.title AS product_title,
                       i.on_hand_qty,
                       i.reserved_qty,
                       i.available_qty,
                       i.version,
                       i.updated_at
                """ + INVENTORY_FROM + filter.sql()
                // 按当前表达式继续组合固定文本“ ORDER BY w.name, w.id, s.sku_code, s.id LIMIT ? OFFSET ?”。
                + " ORDER BY w.name, w.id, s.sku_code, s.id LIMIT ? OFFSET ?",
                // 声明逐行读取或批量写入回调，把当前行字段映射到业务对象或 SQL 参数。
                (resultSet, rowNumber) -> toInventory(resultSet),
                // 在当前参数位置传入按 SQL 占位符顺序排列的绑定参数数组。
                arguments.toArray());
        // 组装并返回库存余额列表及分页总数。
        return new InventoryBalancePage(
                // 按调用顺序传入商品明细集合、按“符合筛选条件的总数等于空值”选择0 这一固定数值或符合筛选条件的总数、已解析的仓储查询条件中的请求页码、已解析的仓储查询条件中的每页条数。
                items, total == null ? 0 : total, query.page(), query.size());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 检查库存余额是否位于当前账号可读的仓库范围。
    public boolean canReadInventory(WarehouseAccessScope scope, long inventoryId) {
        // 初始化按占位符顺序收集的 SQL 参数，用于按顺序收集本次数据。
        List<Object> arguments = new ArrayList<>();
        // 按 SQL 占位符出现的顺序绑定库存余额编号，使筛选值不会改变 SQL 结构。
        arguments.add(inventoryId);
        // 准备仓库范围限制 SQL 片段：为普通账号追加仓库分配限制，管理员可使用全仓范围所得结果。
        String scopeSql = warehouseScopeSql(scope, arguments, "i.warehouse_id");
        // 准备统计得到的记录数：参数化 SQL 返回的单值查询结果。
        // SQL 查询：库存余额表；问号参数由调用处按顺序绑定。
        Long count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_inventory i
                WHERE i.id = ?
                """ + scopeSql, Long.class, arguments.toArray());
        // 返回统计得到的记录数不等于空值，且统计得到的记录数大于0 这一固定数值。
        return count != null && count > 0;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按仓库范围分页读取指定库存的变更流水。
    public InventoryLedgerPage findInventoryLedger(
            // 按调用顺序传入本次鉴权得到的仓库访问范围、库存余额编号、请求页码、每页条数。
            WarehouseAccessScope scope, long inventoryId, int page, int size) {
        // 初始化统计总数的绑定参数，用于按顺序收集本次数据。
        List<Object> countArguments = new ArrayList<>();
        // 按 SQL 占位符出现的顺序绑定库存余额编号，使筛选值不会改变 SQL 结构。
        countArguments.add(inventoryId);
        // 准备统计查询的仓库范围限制：为普通账号追加仓库分配限制，管理员可使用全仓范围所得结果。
        String countScope = warehouseScopeSql(scope, countArguments, "i.warehouse_id");
        // 准备符合筛选条件的总数：参数化 SQL 返回的单值查询结果。
        // SQL 查询：库存变更流水表、库存余额表；问号参数由调用处按顺序绑定。
        Long total = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_inventory_log l
                JOIN mall_inventory i
                  ON i.warehouse_id = l.warehouse_id AND i.sku_id = l.sku_id
                WHERE i.id = ?
                """ + countScope, Long.class, countArguments.toArray());

        // 初始化列表查询的绑定参数，用于按顺序收集本次数据。
        List<Object> listArguments = new ArrayList<>();
        // 按 SQL 占位符出现的顺序绑定库存余额编号，使筛选值不会改变 SQL 结构。
        listArguments.add(inventoryId);
        // 准备明细查询的仓库范围限制：为普通账号追加仓库分配限制，管理员可使用全仓范围所得结果。
        String listScope = warehouseScopeSql(scope, listArguments, "i.warehouse_id");
        // 按 SQL 占位符出现的顺序绑定每页条数，使筛选值不会改变 SQL 结构。
        listArguments.add(size);
        // 按 SQL 占位符出现的顺序绑定由请求页码组成的当前调用数据减1 这一固定数值乘每页条数，使筛选值不会改变 SQL 结构。
        listArguments.add((long) (page - 1) * size);
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：库存变更流水表、库存余额表；问号参数由调用处按顺序绑定。
        List<InventoryLedgerEntry> items = jdbcTemplate.query("""
                SELECT l.id,
                       l.order_id,
                       l.biz_type,
                       l.delta_on_hand,
                       l.delta_reserved,
                       l.before_on_hand,
                       l.after_on_hand,
                       l.before_reserved,
                       l.after_reserved,
                       l.reason,
                       l.actor_user_id,
                       l.trace_id,
                       l.created_at
                FROM mall_inventory_log l
                JOIN mall_inventory i
                  ON i.warehouse_id = l.warehouse_id AND i.sku_id = l.sku_id
                WHERE i.id = ?
                """ + listScope + " ORDER BY l.created_at DESC, l.id DESC LIMIT ? OFFSET ?",
                // 声明逐行读取或批量写入回调，把当前行字段映射到业务对象或 SQL 参数。
                (resultSet, rowNumber) -> toLedgerEntry(resultSet),
                // 在当前参数位置传入按 SQL 占位符顺序排列的绑定参数数组。
                listArguments.toArray());
        // 组装并返回指定库存余额的流水列表及分页总数。
        return new InventoryLedgerPage(
                // 按调用顺序传入库存余额编号、商品明细集合、按“符合筛选条件的总数等于空值”选择0 这一固定数值或符合筛选条件的总数、请求页码、每页条数。
                inventoryId, items, total == null ? 0 : total, page, size);
    }

    // 拼接库存筛选条件并绑定搜索关键字。
    private SqlFilter inventoryFilter(
            // 按调用顺序传入本次鉴权得到的仓库访问范围、已解析的仓储查询条件。
            WarehouseAccessScope scope, InventorySearchQuery query) {
        // 初始化参数化 SQL 语句，用于逐项拼接参数化查询条件。
        StringBuilder sql = new StringBuilder();
        // 初始化按占位符顺序收集的 SQL 参数，用于按顺序收集本次数据。
        List<Object> arguments = new ArrayList<>();
        // 按指定来源校验并去重追加物流事件，返回前复验权限。
        sql.append(warehouseScopeSql(scope, arguments, "i.warehouse_id"));
        // 当已解析的仓储查询条件中的仓库编号不等于空值时处理此分支。
        if (query.warehouseId() != null) {
            // 按指定来源校验并去重追加物流事件，返回前复验权限。
            sql.append("AND i.warehouse_id = ?\n");
            // 按 SQL 占位符出现的顺序绑定已解析的仓储查询条件中的仓库编号，使筛选值不会改变 SQL 结构。
            arguments.add(query.warehouseId());
        }
        // 当已解析的仓储查询条件中的规格商品编号不等于空值时处理此分支。
        if (query.skuId() != null) {
            // 按指定来源校验并去重追加物流事件，返回前复验权限。
            sql.append("AND i.sku_id = ?\n");
            // 按 SQL 占位符出现的顺序绑定已解析的仓储查询条件中的规格商品编号，使筛选值不会改变 SQL 结构。
            arguments.add(query.skuId());
        }
        // 当已解析的仓储查询条件中的清理空白后的搜索关键字不等于空值时处理此分支。
        if (query.keyword() != null) {
            // 按指定来源校验并去重追加物流事件，返回前复验权限。
            // SQL 查询：拼接当前查询所需的条件或选择列；问号参数由调用处按顺序绑定。
            sql.append("""
                    AND LOCATE(LOWER(?), LOWER(CONCAT_WS(' ',
                      w.warehouse_code, w.name, s.sku_code, p.product_no, p.title,
                      CAST(i.id AS CHAR), CAST(s.id AS CHAR)))) > 0
                    """);
            // 按 SQL 占位符出现的顺序绑定已解析的仓储查询条件中的清理空白后的搜索关键字，使筛选值不会改变 SQL 结构。
            arguments.add(query.keyword());
        }
        // 组装并返回一段动态查询条件及按占位符顺序排列的绑定参数。
        return new SqlFilter(sql.toString(), List.copyOf(arguments));
    }

    // 为普通账号追加仓库分配限制，管理员可使用全仓范围。
    private String warehouseScopeSql(
            // 按调用顺序传入本次鉴权得到的仓库访问范围、按占位符顺序收集的 SQL 参数、需要施加访问范围的仓库列名。
            WarehouseAccessScope scope, List<Object> arguments, String warehouseColumn) {
        // 普通账号需要追加仓库分配条件；全仓管理员无需此限制。
        if (scope.allWarehouses()) {
            // 返回固定文本“”。
            return "";
        }
        // 按 SQL 占位符出现的顺序绑定本次鉴权得到的仓库访问范围中的用户编号，使筛选值不会改变 SQL 结构。
        arguments.add(scope.userId());
        // 返回下方参数化 SQL 的查询或写入结果。
        // SQL 查询：用户仓库分配表；问号参数由调用处按顺序绑定。
        // 普通账号仅匹配其当前分配的仓库。
        return """
                AND EXISTS (
                  SELECT 1
                  FROM sys_user_warehouse uw
                  WHERE uw.user_id = ? AND uw.warehouse_id = %s
                )
                """.formatted(warehouseColumn);
    }

    // 把库存余额查询行转换为领域记录。
    private InventoryBalance toInventory(ResultSet resultSet) throws SQLException {
        // 组装并返回库存余额以及仓库商品规格的展示信息。
        return new InventoryBalance(
                // 读取数据库 id 列的记录编号并填入当前业务对象。
                resultSet.getLong("id"),
                // 读取数据库 warehouse_id 列的仓库编号并填入当前业务对象。
                resultSet.getLong("warehouse_id"),
                // 读取数据库 warehouse_code 列的仓库编码并填入当前业务对象。
                resultSet.getString("warehouse_code"),
                // 读取数据库 warehouse_name 列的仓库名称并填入当前业务对象。
                resultSet.getString("warehouse_name"),
                // 读取数据库 warehouse_status 列的仓库启用状态并填入当前业务对象。
                resultSet.getString("warehouse_status"),
                // 读取数据库 sku_id 列的规格商品编号并填入当前业务对象。
                resultSet.getLong("sku_id"),
                // 读取数据库 sku_code 列的规格编码并填入当前业务对象。
                resultSet.getString("sku_code"),
                // 读取数据库 sku_status 列的规格启用状态并填入当前业务对象。
                resultSet.getString("sku_status"),
                // 读取数据库 product_id 列的商品编号并填入当前业务对象。
                resultSet.getLong("product_id"),
                // 读取数据库 product_no 列的商品业务号并填入当前业务对象。
                resultSet.getString("product_no"),
                // 读取数据库 product_title 列的商品标题并填入当前业务对象。
                resultSet.getString("product_title"),
                // 读取数据库 on_hand_qty 列的现存库存数量并填入当前业务对象。
                resultSet.getInt("on_hand_qty"),
                // 读取数据库 reserved_qty 列的预占库存数量并填入当前业务对象。
                resultSet.getInt("reserved_qty"),
                // 读取数据库 available_qty 列的可用库存数量并填入当前业务对象。
                resultSet.getInt("available_qty"),
                // 读取数据库 version 列的数据版本号并填入当前业务对象。
                resultSet.getInt("version"),
                // 读取数据库 updated_at 列转换后的业务时间并填入当前业务对象。
                resultSet.getTimestamp("updated_at").toLocalDateTime());
    }

    // 将库存流水查询行转换为领域记录并保留可空编号。
    private InventoryLedgerEntry toLedgerEntry(ResultSet resultSet) throws SQLException {
        // 读取数据库 order_id 列的订单编号并填入当前业务对象。
        long orderId = resultSet.getLong("order_id");
        // 检查上一次 JDBC 数值读取是否为 SQL NULL，避免将空编号误当成零。
        Long nullableOrderId = resultSet.wasNull() ? null : orderId;
        // 读取数据库 actor_user_id 列的操作账号编号并填入当前业务对象。
        long actorUserId = resultSet.getLong("actor_user_id");
        // 检查上一次 JDBC 数值读取是否为 SQL NULL，避免将空编号误当成零。
        Long nullableActorUserId = resultSet.wasNull() ? null : actorUserId;
        // 组装并返回一笔库存变更的业务原因数量前后值操作者和时间。
        return new InventoryLedgerEntry(
                // 读取数据库 id 列的记录编号并填入当前业务对象。
                resultSet.getLong("id"),
                // 在当前参数位置传入可为空的订单编号。
                nullableOrderId,
                // 读取数据库 biz_type 列的bizType并填入当前业务对象。
                resultSet.getString("biz_type"),
                // 读取数据库 delta_on_hand 列的现存量增减值并填入当前业务对象。
                resultSet.getInt("delta_on_hand"),
                // 读取数据库 delta_reserved 列的预占量增减值并填入当前业务对象。
                resultSet.getInt("delta_reserved"),
                // 读取数据库 before_on_hand 列的变更前现存量并填入当前业务对象。
                resultSet.getInt("before_on_hand"),
                // 读取数据库 after_on_hand 列的调整后现存量并填入当前业务对象。
                resultSet.getInt("after_on_hand"),
                // 读取数据库 before_reserved 列的变更前预占量并填入当前业务对象。
                resultSet.getInt("before_reserved"),
                // 读取数据库 after_reserved 列的变更后预占量并填入当前业务对象。
                resultSet.getInt("after_reserved"),
                // 读取数据库 reason 列的本次操作原因并填入当前业务对象。
                resultSet.getString("reason"),
                // 在当前参数位置传入可为空的操作账号编号。
                nullableActorUserId,
                // 读取数据库 trace_id 列的本次操作的链路追踪编号并填入当前业务对象。
                resultSet.getString("trace_id"),
                // 读取数据库 created_at 列转换后的业务时间并填入当前业务对象。
                resultSet.getTimestamp("created_at").toLocalDateTime());
    }

    // 封装一段动态查询条件及按占位符顺序排列的绑定参数。
    private record SqlFilter(String sql, List<Object> arguments) {
    }
}
