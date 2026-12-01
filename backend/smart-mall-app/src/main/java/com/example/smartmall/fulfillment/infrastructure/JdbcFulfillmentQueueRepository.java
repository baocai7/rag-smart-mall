// 本文件属于履约模块的数据库和 Redis 等外部适配包。
package com.example.smartmall.fulfillment.infrastructure;

// 引入 FulfillmentOrderGroup，用于封装队列中的订单仓库分组及剩余预占商品和收件密文。
import com.example.smartmall.fulfillment.domain.FulfillmentOrderGroup;
// 引入 FulfillmentQueuePage，用于封装按仓库范围筛选的待履约分组分页结果。
import com.example.smartmall.fulfillment.domain.FulfillmentQueuePage;
// 引入 FulfillmentQueueQuery，用于封装解析完成的履约队列仓库状态支付时间和分页条件。
import com.example.smartmall.fulfillment.domain.FulfillmentQueueQuery;
// 引入 FulfillmentQueueRepository，用于定义授权仓库待履约分组与商品明细的分页查询的数据访问契约。
import com.example.smartmall.fulfillment.domain.FulfillmentQueueRepository;
// 引入 WarehouseAccessScope，用于表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
// 使用 ResultSet 读取数据库列或转换数据库时间。
import java.sql.ResultSet;
// 使用 SQLException 读取数据库列或转换数据库时间。
import java.sql.SQLException;
// 使用 Timestamp 读取数据库列或转换数据库时间。
import java.sql.Timestamp;
// 引入 ArrayList，用于按顺序收集测试请求或业务明细的列表。
import java.util.ArrayList;
// 引入 HashMap，用于按业务键保存数据的映射。
import java.util.HashMap;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Map 保存集合可选结果或处理编码。
import java.util.Map;
// 使用 Collectors 保存集合可选结果或处理编码。
import java.util.stream.Collectors;
// 使用 JdbcTemplate 执行参数化 SQL 或映射查询结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Repository;

// 注册数据库访问适配器，便于注入及异常转换。
@Repository
// 通过 JDBC 参数化 SQL 实现授权仓库待履约分组与商品明细的分页查询。
public class JdbcFulfillmentQueueRepository implements FulfillmentQueueRepository {

    // 准备履约队列复用的表关联与预占聚合条件：下方参数化 SQL 的查询或写入结果。
    // SQL 查询：库存变更流水表、订单主表、仓库表、订单地址快照表、发货单表；问号参数由调用处按顺序绑定。
    private static final String QUEUE_FROM = """
            FROM (
              SELECT l.order_id, l.warehouse_id
              FROM mall_inventory_log l
              JOIN mall_order queue_order ON queue_order.id = l.order_id
              WHERE l.order_id IS NOT NULL
                AND queue_order.status IN ('PAID', 'PICKING')
                AND queue_order.paid_at IS NOT NULL
              GROUP BY l.order_id, l.warehouse_id
              HAVING SUM(l.delta_reserved) > 0
            ) queue_group
            JOIN mall_order o ON o.id = queue_group.order_id
            JOIN mall_warehouse w ON w.id = queue_group.warehouse_id
            JOIN mall_order_address a ON a.order_id = o.id
            WHERE NOT EXISTS (
              SELECT 1
              FROM mall_shipment claimed
              WHERE claimed.order_id = queue_group.order_id
                AND claimed.warehouse_id = queue_group.warehouse_id
            )
            """;

    // 保存JDBC 参数化查询与写入入口依赖或数据，供本类方法复用。
    private final JdbcTemplate jdbcTemplate;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public JdbcFulfillmentQueueRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造注入的JDBC 参数化查询与写入入口，供后续业务步骤复用。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按授权仓库筛选仍有待履约预占的订单分组。
    public FulfillmentQueuePage findQueue(
            // 按调用顺序传入本次鉴权得到的仓库访问范围、已解析的仓储查询条件。
            WarehouseAccessScope scope, FulfillmentQueueQuery query) {
        // 准备动态 SQL 条件与绑定参数：拼接队列筛选和仓库范围条件，同时收集绑定参数所得结果。
        SqlFilter filter = queueFilter(scope, query);
        // 准备符合筛选条件的总数：参数化 SQL 返回的单值查询结果。
        Long total = jdbcTemplate.queryForObject(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT COUNT(*) " + QUEUE_FROM + filter.sql(),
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
        List<Header> headers = jdbcTemplate.query("""
                SELECT o.id AS order_id,
                       o.order_no,
                       o.status,
                       o.paid_at,
                       o.created_at,
                       o.version,
                       w.id AS warehouse_id,
                       w.warehouse_code,
                       w.name AS warehouse_name,
                       a.receiver_cipher,
                       a.phone_cipher,
                       a.province_code,
                       a.city_code,
                       a.district_code,
                       a.detail_cipher
                """ + QUEUE_FROM + filter.sql()
                // 按当前表达式继续组合固定文本“ ORDER BY o.paid_at, o.id, w.id LIMIT ? OFFSET ?”。
                + " ORDER BY o.paid_at, o.id, w.id LIMIT ? OFFSET ?",
                // 声明逐行读取或批量写入回调，把当前行字段映射到业务对象或 SQL 参数。
                (resultSet, rowNumber) -> toHeader(resultSet),
                // 在当前参数位置传入按 SQL 占位符顺序排列的绑定参数数组。
                arguments.toArray());

        // 准备商品明细集合：批量加载分页内订单与仓库分组的剩余履约明细所得结果。
        Map<GroupKey, List<FulfillmentOrderGroup.Line>> lines = loadLines(headers);
        // 准备商品明细集合：逐项映射业务字段后得到的结果集合。
        List<FulfillmentOrderGroup> items = headers.stream().map(header -> new FulfillmentOrderGroup(
                // 在当前参数位置传入当前订单仓库分组头中的订单编号。
                header.orderId(),
                // 在当前参数位置传入当前订单仓库分组头中的订单业务号。
                header.orderNo(),
                // 在当前参数位置传入当前订单仓库分组头中的当前状态。
                header.status(),
                // 在当前参数位置传入当前订单仓库分组头中的支付成功时间。
                header.paidAt(),
                // 在当前参数位置传入当前订单仓库分组头中的记录创建时间。
                header.createdAt(),
                // 在当前参数位置传入当前订单仓库分组头中的数据版本号。
                header.version(),
                // 在当前参数位置传入当前订单仓库分组头中的仓库编号。
                header.warehouseId(),
                // 在当前参数位置传入当前订单仓库分组头中的仓库编码。
                header.warehouseCode(),
                // 在当前参数位置传入当前订单仓库分组头中的仓库名称。
                header.warehouseName(),
                // 返回收货人密文字节副本以保护快照。
                header.receiverCipher(),
                // 返回联系电话密文字节副本以保护快照。
                header.phoneCipher(),
                // 在当前参数位置传入当前订单仓库分组头中的省级区划编码。
                header.provinceCode(),
                // 在当前参数位置传入当前订单仓库分组头中的市级区划编码。
                header.cityCode(),
                // 在当前参数位置传入当前订单仓库分组头中的区县区划编码。
                header.districtCode(),
                // 返回详细地址密文字节副本以保护快照。
                header.detailCipher(),
                // 构造当前测试声明的值或参数组合。
                lines.getOrDefault(new GroupKey(header.orderId(), header.warehouseId()), List.of())))
                // 将前面的逐项处理结果收集为列表。
                .toList();
        // 组装并返回按仓库范围筛选的待履约分组分页结果。
        return new FulfillmentQueuePage(
                // 按调用顺序传入商品明细集合、按“符合筛选条件的总数等于空值”选择0 这一固定数值或符合筛选条件的总数、已解析的仓储查询条件中的请求页码、已解析的仓储查询条件中的每页条数。
                items, total == null ? 0 : total, query.page(), query.size());
    }

    // 批量加载分页内订单与仓库分组的剩余履约明细。
    private Map<GroupKey, List<FulfillmentOrderGroup.Line>> loadLines(List<Header> headers) {
        // 当当前集合或可选结果为空的判断时处理此分支。
        if (headers.isEmpty()) {
            // 返回构造当前测试声明的值或参数组合所得结果。
            return Map.of();
        }
        // 准备订单与仓库分组的查询条件：当前业务明细的逐项处理流。
        String predicates = headers.stream()
                // 把上游每项数据转换为当前需要的字段或业务对象。
                .map(ignored -> "(reserve.order_id = ? AND reserve.warehouse_id = ?)")
                // 在当前参数位置传入按声明的分隔符连接规格值或受控 SQL 条件。
                .collect(Collectors.joining(" OR "));
        // 初始化按占位符顺序收集的 SQL 参数，用于按顺序收集本次数据。
        List<Object> arguments = new ArrayList<>();
        // 逐项处理队列分页中的订单仓库分组头，每次取出一个当前订单仓库分组头。
        for (Header header : headers) {
            // 按 SQL 占位符出现的顺序绑定当前订单仓库分组头中的订单编号，使筛选值不会改变 SQL 结构。
            arguments.add(header.orderId());
            // 按 SQL 占位符出现的顺序绑定当前订单仓库分组头中的仓库编号，使筛选值不会改变 SQL 结构。
            arguments.add(header.warehouseId());
        }
        // 初始化本次处理结果，用于按业务键快速定位数据。
        Map<GroupKey, List<FulfillmentOrderGroup.Line>> result = new HashMap<>();
        // 准备批量加载分组明细的 SQL：下方参数化 SQL 的查询或写入结果。
        // SQL 查询：库存变更流水表、订单商品明细表；问号参数由调用处按顺序绑定。
        // 以预占流水增减之和计算尚待处理的库存预占；按声明的时间编号或仓库规格顺序保持结果与加锁次序稳定。
        String lineSql = """
                SELECT reserve.order_id,
                       reserve.warehouse_id,
                       oi.id AS order_item_id,
                       oi.sku_id,
                       oi.sku_code_snapshot,
                       oi.title_snapshot,
                       CAST(oi.spec_snapshot AS CHAR) AS spec_json,
                       oi.quantity,
                       reserve.remaining_quantity
                FROM (
                  SELECT order_id, warehouse_id, sku_id,
                         SUM(delta_reserved) AS remaining_quantity
                  FROM mall_inventory_log
                  WHERE order_id IS NOT NULL
                  GROUP BY order_id, warehouse_id, sku_id
                  HAVING SUM(delta_reserved) > 0
                ) reserve
                JOIN mall_order_item oi
                  ON oi.order_id = reserve.order_id AND oi.sku_id = reserve.sku_id
                WHERE %s
                ORDER BY reserve.order_id, reserve.warehouse_id, oi.id
                """.formatted(predicates);
        // 执行参数化查询并将每行映射为领域对象。
        jdbcTemplate.query(lineSql, resultSet -> {
            // 创建本次使用的键值：封装订单编号与仓库编号构成的履约分组键。
            GroupKey key = new GroupKey(
                    // 按调用顺序传入数据库 order_id 列的订单编号、数据库 warehouse_id 列的仓库编号。
                    resultSet.getLong("order_id"), resultSet.getLong("warehouse_id"));
            // 收集本次逐项处理的业务结果。
            result.computeIfAbsent(key, ignored -> new ArrayList<>()).add(
                    // 在此参数位置构造封装当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
                    new FulfillmentOrderGroup.Line(
                            // 读取数据库 order_item_id 列的订单明细编号并填入当前业务对象。
                            resultSet.getLong("order_item_id"),
                            // 读取数据库 sku_id 列的规格商品编号并填入当前业务对象。
                            resultSet.getLong("sku_id"),
                            // 读取数据库 sku_code_snapshot 列的下单时规格编码快照并填入当前业务对象。
                            resultSet.getString("sku_code_snapshot"),
                            // 读取数据库 title_snapshot 列的下单时商品标题快照并填入当前业务对象。
                            resultSet.getString("title_snapshot"),
                            // 读取数据库 spec_json 列的商品规格 JSON并填入当前业务对象。
                            resultSet.getString("spec_json"),
                            // 读取数据库 quantity 列的本行商品数量并填入当前业务对象。
                            resultSet.getInt("quantity"),
                            // 读取数据库 remaining_quantity 列的尚未发出的预占数量并填入当前业务对象。
                            resultSet.getInt("remaining_quantity")));
        // 结束当前行映射回调，并按顺序传入本次查询需要的编号绑定参数。
        }, arguments.toArray());
        // 返回本次处理结果。
        return result;
    }

    // 拼接队列筛选和仓库范围条件，同时收集绑定参数。
    private SqlFilter queueFilter(
            // 按调用顺序传入本次鉴权得到的仓库访问范围、已解析的仓储查询条件。
            WarehouseAccessScope scope, FulfillmentQueueQuery query) {
        // 初始化参数化 SQL 语句，用于逐项拼接参数化查询条件。
        StringBuilder sql = new StringBuilder();
        // 初始化按占位符顺序收集的 SQL 参数，用于按顺序收集本次数据。
        List<Object> arguments = new ArrayList<>();
        // 普通账号需要追加仓库分配条件；全仓管理员无需此限制。
        if (!scope.allWarehouses()) {
            // 按指定来源校验并去重追加物流事件，返回前复验权限。
            // SQL 查询：用户仓库分配表；问号参数由调用处按顺序绑定。
            // 普通账号仅匹配其当前分配的仓库。
            sql.append("""
                    AND EXISTS (
                      SELECT 1
                      FROM sys_user_warehouse uw
                      WHERE uw.user_id = ? AND uw.warehouse_id = w.id
                    )
                    """);
            // 按 SQL 占位符出现的顺序绑定本次鉴权得到的仓库访问范围中的用户编号，使筛选值不会改变 SQL 结构。
            arguments.add(scope.userId());
        }
        // 当已解析的仓储查询条件中的仓库编号不等于空值时处理此分支。
        if (query.warehouseId() != null) {
            // 按指定来源校验并去重追加物流事件，返回前复验权限。
            sql.append("AND w.id = ?\n");
            // 按 SQL 占位符出现的顺序绑定已解析的仓储查询条件中的仓库编号，使筛选值不会改变 SQL 结构。
            arguments.add(query.warehouseId());
        }
        // 当已解析的仓储查询条件中的当前状态不等于空值时处理此分支。
        if (query.status() != null) {
            // 按指定来源校验并去重追加物流事件，返回前复验权限。
            sql.append("AND o.status = ?\n");
            // 按 SQL 占位符出现的顺序绑定已解析的仓储查询条件中的当前状态，使筛选值不会改变 SQL 结构。
            arguments.add(query.status());
        }
        // 当已解析的仓储查询条件中的支付时间范围下界不等于空值时处理此分支。
        if (query.paidFrom() != null) {
            // 按指定来源校验并去重追加物流事件，返回前复验权限。
            sql.append("AND o.paid_at >= ?\n");
            // 按 SQL 占位符出现的顺序绑定将业务对象映射为接口传输结构所得结果，使筛选值不会改变 SQL 结构。
            arguments.add(Timestamp.from(query.paidFrom()));
        }
        // 当已解析的仓储查询条件中的支付时间范围上界不等于空值时处理此分支。
        if (query.paidTo() != null) {
            // 按指定来源校验并去重追加物流事件，返回前复验权限。
            sql.append("AND o.paid_at <= ?\n");
            // 按 SQL 占位符出现的顺序绑定将业务对象映射为接口传输结构所得结果，使筛选值不会改变 SQL 结构。
            arguments.add(Timestamp.from(query.paidTo()));
        }
        // 组装并返回一段动态查询条件及按占位符顺序排列的绑定参数。
        return new SqlFilter(sql.toString(), List.copyOf(arguments));
    }

    // 从查询行构造履约订单仓库分组头。
    private Header toHeader(ResultSet resultSet) throws SQLException {
        // 组装并返回履约队列主信息和收件地址密文快照。
        return new Header(
                // 读取数据库 order_id 列的订单编号并填入当前业务对象。
                resultSet.getLong("order_id"),
                // 读取数据库 order_no 列的订单业务号并填入当前业务对象。
                resultSet.getString("order_no"),
                // 读取数据库 status 列的当前状态并填入当前业务对象。
                resultSet.getString("status"),
                // 读取数据库 paid_at 列转换后的业务时间并填入当前业务对象。
                resultSet.getTimestamp("paid_at").toInstant(),
                // 读取数据库 created_at 列转换后的业务时间并填入当前业务对象。
                resultSet.getTimestamp("created_at").toInstant(),
                // 读取数据库 version 列的数据版本号并填入当前业务对象。
                resultSet.getInt("version"),
                // 读取数据库 warehouse_id 列的仓库编号并填入当前业务对象。
                resultSet.getLong("warehouse_id"),
                // 读取数据库 warehouse_code 列的仓库编码并填入当前业务对象。
                resultSet.getString("warehouse_code"),
                // 读取数据库 warehouse_name 列的仓库名称并填入当前业务对象。
                resultSet.getString("warehouse_name"),
                // 读取数据库 receiver_cipher 列的收货人姓名密文并填入当前业务对象。
                resultSet.getBytes("receiver_cipher"),
                // 读取数据库 phone_cipher 列的收货联系电话密文并填入当前业务对象。
                resultSet.getBytes("phone_cipher"),
                // 读取数据库 province_code 列的省级区划编码并填入当前业务对象。
                resultSet.getString("province_code"),
                // 读取数据库 city_code 列的市级区划编码并填入当前业务对象。
                resultSet.getString("city_code"),
                // 读取数据库 district_code 列的区县区划编码并填入当前业务对象。
                resultSet.getString("district_code"),
                // 读取数据库 detail_cipher 列的详细地址密文并填入当前业务对象。
                resultSet.getBytes("detail_cipher"));
    }

    // 封装订单编号与仓库编号构成的履约分组键。
    private record GroupKey(long orderId, long warehouseId) {
    }

    // 封装一段动态查询条件及按占位符顺序排列的绑定参数。
    private record SqlFilter(String sql, List<Object> arguments) {
    }

    // 封装履约队列主信息和收件地址密文快照。
    private record Header(
            // 声明订单编号。
            long orderId,
            // 声明订单业务号。
            String orderNo,
            // 声明当前状态。
            String status,
            // 声明支付成功时间。
            java.time.Instant paidAt,
            // 声明记录创建时间。
            java.time.Instant createdAt,
            // 声明数据版本号。
            int version,
            // 声明仓库编号。
            long warehouseId,
            // 声明仓库编码。
            String warehouseCode,
            // 声明仓库名称。
            String warehouseName,
            // 声明收货人姓名密文。
            byte[] receiverCipher,
            // 声明收货联系电话密文。
            byte[] phoneCipher,
            // 声明省级区划编码。
            String provinceCode,
            // 声明市级区划编码。
            String cityCode,
            // 声明区县区划编码。
            String districtCode,
            // 声明详细地址密文。
            byte[] detailCipher) {

        // 构造记录时校验边界或复制可变数据，保证保存后的快照有效且不受外部修改。
        private Header {
            // 复制收货人姓名密文的字节内容，保护已形成的快照不被外部修改。
            receiverCipher = receiverCipher.clone();
            // 复制收货联系电话密文的字节内容，保护已形成的快照不被外部修改。
            phoneCipher = phoneCipher.clone();
            // 复制详细地址密文的字节内容，保护已形成的快照不被外部修改。
            detailCipher = detailCipher.clone();
        }

        // 实现父接口契约或替换记录的默认方法。
        @Override
        // 返回收货人密文字节副本以保护快照。
        public byte[] receiverCipher() {
            // 返回收货人姓名密文的独立字节副本，防止调用方修改内部数组。
            return receiverCipher.clone();
        }

        // 实现父接口契约或替换记录的默认方法。
        @Override
        // 返回联系电话密文字节副本以保护快照。
        public byte[] phoneCipher() {
            // 返回收货联系电话密文的独立字节副本，防止调用方修改内部数组。
            return phoneCipher.clone();
        }

        // 实现父接口契约或替换记录的默认方法。
        @Override
        // 返回详细地址密文字节副本以保护快照。
        public byte[] detailCipher() {
            // 返回详细地址密文的独立字节副本，防止调用方修改内部数组。
            return detailCipher.clone();
        }
    }
}
