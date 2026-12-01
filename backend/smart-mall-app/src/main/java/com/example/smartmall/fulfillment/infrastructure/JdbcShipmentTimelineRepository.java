// 本文件属于履约模块的数据库和 Redis 等外部适配包。
package com.example.smartmall.fulfillment.infrastructure;

// 引入 ShipmentTimeline，用于封装承运商运单号与按时间排列的顾客可见物流事件。
import com.example.smartmall.fulfillment.domain.ShipmentTimeline;
// 引入 ShipmentTimelineRepository，用于定义最新发货单与顾客可见物流轨迹查询的数据访问契约。
import com.example.smartmall.fulfillment.domain.ShipmentTimelineRepository;
// 引入 ArrayList，用于按顺序收集测试请求或业务明细的列表。
import java.util.ArrayList;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 JdbcTemplate 执行参数化 SQL 或映射查询结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 使用 RowCallbackHandler 执行参数化 SQL 或映射查询结果。
import org.springframework.jdbc.core.RowCallbackHandler;
// 引入 Repository，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Repository;

// 注册数据库访问适配器，便于注入及异常转换。
@Repository
// 通过 JDBC 参数化 SQL 实现最新发货单与顾客可见物流轨迹查询。
public class JdbcShipmentTimelineRepository implements ShipmentTimelineRepository {

    // 保存JDBC 参数化查询与写入入口依赖或数据，供本类方法复用。
    private final JdbcTemplate jdbcTemplate;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public JdbcShipmentTimelineRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造注入的JDBC 参数化查询与写入入口，供后续业务步骤复用。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 读取订单最新发货单中顾客可见的物流轨迹。
    public Optional<ShipmentTimeline> findLatestForOrder(long orderId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：发货单表；问号参数由调用处按顺序绑定。
        // 按声明的时间编号或仓库规格顺序保持结果与加锁次序稳定。
        List<ShipmentRow> shipments = jdbcTemplate.query("""
                SELECT id, carrier_name, tracking_no
                FROM mall_shipment
                WHERE order_id = ? AND status <> 'CREATED'
                ORDER BY COALESCE(shipped_at, updated_at) DESC, id DESC
                """, (resultSet, rowNumber) -> new ShipmentRow(
                // 读取数据库 id 列的记录编号并填入当前业务对象。
                resultSet.getLong("id"),
                // 读取数据库 carrier_name 列的承运商名称并填入当前业务对象。
                resultSet.getString("carrier_name"),
                // 读取数据库 tracking_no 列的物流运单号并填入当前业务对象。
                resultSet.getString("tracking_no")), orderId);
        // 当当前集合或可选结果为空的判断时处理此分支。
        if (shipments.isEmpty()) {
            // 没有找到符合条件的业务记录，返回空的 Optional 让上层决定缺省值或资源错误。
            return Optional.empty();
        }

        // 准备最新一条记录：查询结果的第一条匹配记录。
        ShipmentRow latest = shipments.getFirst();
        // 初始化事件明细集合，用于按顺序收集本次数据。
        List<ShipmentTimeline.Event> events = new ArrayList<>();
        // 执行参数化查询并将每行映射为领域对象。
        // SQL 查询：物流事件表；问号参数由调用处按顺序绑定。
        // 只返回允许顾客查看的物流事件；按声明的时间编号或仓库规格顺序保持结果与加锁次序稳定。
        jdbcTemplate.query("""
                SELECT event_type, event_time, description, source
                FROM mall_shipment_event
                WHERE shipment_id = ? AND visible_to_user = 1
                ORDER BY event_time DESC, id DESC
                """, (RowCallbackHandler) resultSet -> events.add(new ShipmentTimeline.Event(
                // 读取数据库 event_type 列的物流事件类型并填入当前业务对象。
                resultSet.getString("event_type"),
                // 读取数据库 description 列的业务补充说明并填入当前业务对象。
                resultSet.getString("description"),
                // 读取数据库 event_time 列转换后的业务时间并填入当前业务对象。
                resultSet.getTimestamp("event_time").toInstant(),
                // 读取数据库 source 列的事件来源标识并填入当前业务对象。
                resultSet.getString("source"))), latest.id());
        // 当当前集合或可选结果为空的判断时处理此分支。
        if (events.isEmpty()) {
            // 没有找到符合条件的业务记录，返回空的 Optional 让上层决定缺省值或资源错误。
            return Optional.empty();
        }
        // 返回构造当前测试声明的值或参数组合所得结果。
        return Optional.of(new ShipmentTimeline(
                // 按调用顺序传入最新一条记录中的承运商名称、最新一条记录中的物流运单号、事件明细集合。
                latest.carrierName(), latest.trackingNo(), events));
    }

    // 封装发货单编号承运商名称与运单号的查询中间记录。
    private record ShipmentRow(long id, String carrierName, String trackingNo) {
    }
}
