// 本文件属于交易模块的数据库和 Redis 等外部适配包。
package com.example.smartmall.trade.infrastructure;

// 引入 PaymentRecord，用于保存模拟支付结果及请求摘要，供支付详情读取和幂等重放。
import com.example.smartmall.trade.domain.PaymentRecord;
// 引入 PaymentRepository，用于定义模拟支付记录、本人订单校验与已支付状态更新的数据访问契约。
import com.example.smartmall.trade.domain.PaymentRepository;
// 使用 ResultSet 读取数据库列或转换数据库时间。
import java.sql.ResultSet;
// 使用 SQLException 读取数据库列或转换数据库时间。
import java.sql.SQLException;
// 使用 Timestamp 读取数据库列或转换数据库时间。
import java.sql.Timestamp;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 JdbcTemplate 执行参数化 SQL 或映射查询结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Repository;

// 注册数据库访问适配器，便于注入及异常转换。
@Repository
// 通过 JDBC 参数化 SQL 实现模拟支付记录、本人订单校验与已支付状态更新。
public class JdbcPaymentRepository implements PaymentRepository {

    // 保存JDBC 参数化查询与写入入口依赖或数据，供本类方法复用。
    private final JdbcTemplate jdbcTemplate;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public JdbcPaymentRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造注入的JDBC 参数化查询与写入入口，供后续业务步骤复用。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 检查账号当前是否具有支付本人订单的权限。
    public boolean canPayOwnOrder(long actorId) {
        // 执行下方实时数据库授权查询，仅明确返回真时允许该业务操作。
        // SQL 查询：用户表、用户角色关联表、角色表、角色权限关联表、权限表；问号参数由调用处按顺序绑定。
        // 根据数据库中仍有效的账号角色和权限判断当前授权。
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='order:pay-own'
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
    // 查询该幂等键对应的历史处理记录。
    public Optional<PaymentRecord> findByIdempotencyKey(String idempotencyKey) {
        // 执行下方参数化查询并以第一条匹配记录组成可选结果，空结果保持未找到。
        return first(jdbcTemplate.query(paymentSelect() + " WHERE p.idempotency_key = ?",
                // 按调用顺序传入将支付查询行转换为支付领域记录的映射回调、防止重复处理的幂等键。
                this::mapPayment, idempotencyKey));
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 读取本人订单最近一次模拟支付记录。
    public Optional<PaymentRecord> findLatestOwnedByOrder(long userId, long orderId) {
        // 执行下方参数化查询并以第一条匹配记录组成可选结果，空结果保持未找到。
        // SQL 查询：拼接当前查询所需的条件或选择列；问号参数由调用处按顺序绑定。
        // 在数据库内限制返回条数或分页范围；按声明的时间编号或仓库规格顺序保持结果与加锁次序稳定。
        return first(jdbcTemplate.query(paymentSelect() + """
                 WHERE p.order_id = ? AND o.user_id = ?
                 ORDER BY p.created_at DESC, p.id DESC
                 LIMIT 1
                """, this::mapPayment, orderId, userId));
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 检查订单编号是否属于该用户。
    public boolean ownedOrderExists(long userId, long orderId) {
        // 准备统计得到的记录数：参数化 SQL 返回的单值查询结果。
        // SQL 查询：订单主表；问号参数由调用处按顺序绑定。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_order
                WHERE id = ? AND user_id = ?
                """, Integer.class, orderId, userId);
        // 返回统计得到的记录数不等于空值，且统计得到的记录数等于1 这一固定数值。
        return count != null && count == 1;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 锁定属于当前用户的订单并读取状态和版本。
    public Optional<PayableOrder> lockOwnedOrder(long userId, long orderId) {
        // 执行下方参数化查询并以第一条匹配记录组成可选结果，空结果保持未找到。
        // SQL 查询：订单主表；问号参数由调用处按顺序绑定。
        // 对命中记录加行锁，在事务结束前协调并发写入。
        return first(jdbcTemplate.query("""
                SELECT id, order_no, status, payable_amount, paid_amount, version
                FROM mall_order
                WHERE id = ? AND user_id = ?
                FOR UPDATE
                """, (resultSet, rowNumber) -> new PayableOrder(
                // 读取数据库 id 列的记录编号并填入当前业务对象。
                resultSet.getLong("id"),
                // 读取数据库 order_no 列的订单业务号并填入当前业务对象。
                resultSet.getString("order_no"),
                // 读取数据库 status 列的当前状态并填入当前业务对象。
                resultSet.getString("status"),
                // 读取数据库 payable_amount 列的应付金额并填入当前业务对象。
                resultSet.getBigDecimal("payable_amount"),
                // 读取数据库 paid_amount 列的已付金额并填入当前业务对象。
                resultSet.getBigDecimal("paid_amount"),
                // 读取数据库 version 列的数据版本号并填入当前业务对象。
                resultSet.getInt("version")), orderId, userId));
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 保存本次模拟支付尝试及请求摘要。
    public void insertPayment(NewPayment payment) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 写入：模拟支付记录表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_payment
                  (id, payment_no, order_id, method, status, amount,
                   idempotency_key, external_txn_no, request_hash, response_code, paid_at)
                VALUES (?, ?, ?, 'MOCK', ?, ?, ?, ?, ?, ?, ?)
                """, payment.id(), payment.paymentNo(), payment.orderId(), payment.status(),
                // 按调用顺序传入支付记录中的金额、支付记录中的防止重复处理的幂等键、支付记录中的模拟渠道交易编号。
                payment.amount(), payment.idempotencyKey(), payment.externalTxnNo(),
                // 按调用顺序传入按固定字段顺序序列化请求并计算 SHA-256 幂等摘要所得结果、将模拟支付结果映射为接口响应码所得结果、将可空业务时刻转换为 JDBC 时间戳所得结果。
                payment.requestHash(), payment.responseCode(), timestamp(payment.paidAt())),
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "payment");
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按预期版本将待支付订单更新为已支付。
    public boolean markOrderPaid(long orderId, int expectedVersion, Instant paidAt) {
        // 执行下方参数化条件更新，后续仅在恰好影响一行时返回成功。
        // SQL 更新：订单主表；问号参数由调用处按顺序绑定。
        // 用预期版本条件拒绝过期并发写入。
        return jdbcTemplate.update("""
                UPDATE mall_order
                SET status = 'PAID', paid_amount = payable_amount, paid_at = ?,
                    version = version + 1
                WHERE id = ? AND status = 'PENDING_PAYMENT' AND version = ?
                """, Timestamp.from(paidAt), orderId, expectedVersion) == 1;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 保存订单状态变更的审计日志。
    public void insertStatusLog(PaymentStatusLog statusLog) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 写入：订单状态日志表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_order_status_log
                  (id, order_id, from_status, to_status, actor_user_id, actor_type,
                   accepted, reason, trace_id)
                VALUES (?, ?, 'PENDING_PAYMENT', 'PAID', ?, 'USER', 1, ?, ?)
                """, statusLog.id(), statusLog.orderId(), statusLog.actorUserId(),
                // 按调用顺序传入订单状态变更日志中的本次操作原因、订单状态变更日志中的本次操作的链路追踪编号。
                statusLog.reason(), statusLog.traceId()), "payment order status log");
    }

    // 提供支付查询复用的主表关联和选择列。
    private String paymentSelect() {
        // 返回下方参数化 SQL 的查询或写入结果。
        // SQL 查询：模拟支付记录表、订单主表；问号参数由调用处按顺序绑定。
        return """
                SELECT p.id, o.user_id, p.payment_no, p.order_id, p.method, p.status,
                       p.amount, p.idempotency_key, p.external_txn_no, p.request_hash,
                       p.response_code, p.paid_at, p.created_at, p.updated_at
                FROM mall_payment p
                JOIN mall_order o ON o.id = p.order_id
                """;
    }

    // 将支付查询行转换为支付领域记录。
    private PaymentRecord mapPayment(ResultSet resultSet, int rowNumber) throws SQLException {
        // 组装并返回保存模拟支付结果及请求摘要，供支付详情读取和幂等重放。
        return new PaymentRecord(
                // 读取数据库 id 列的记录编号并填入当前业务对象。
                resultSet.getLong("id"),
                // 读取数据库 user_id 列的用户编号并填入当前业务对象。
                resultSet.getLong("user_id"),
                // 读取数据库 payment_no 列的支付业务号并填入当前业务对象。
                resultSet.getString("payment_no"),
                // 读取数据库 order_id 列的订单编号并填入当前业务对象。
                resultSet.getLong("order_id"),
                // 读取数据库 method 列的支付方式并填入当前业务对象。
                resultSet.getString("method"),
                // 读取数据库 status 列的当前状态并填入当前业务对象。
                resultSet.getString("status"),
                // 读取数据库 amount 列的金额并填入当前业务对象。
                resultSet.getBigDecimal("amount"),
                // 读取数据库 idempotency_key 列的防止重复处理的幂等键并填入当前业务对象。
                resultSet.getString("idempotency_key"),
                // 读取数据库 external_txn_no 列的模拟渠道交易编号并填入当前业务对象。
                resultSet.getString("external_txn_no"),
                // 读取数据库 request_hash 列的用于比较幂等请求的摘要并填入当前业务对象。
                resultSet.getBytes("request_hash"),
                // 读取数据库 response_code 列的模拟支付响应码并填入当前业务对象。
                resultSet.getString("response_code"),
                // 读取将可空数据库时间戳转换为 UTC 时刻所得结果并填入当前业务对象。
                instant(resultSet.getTimestamp("paid_at")),
                // 读取数据库 created_at 列转换后的业务时间并填入当前业务对象。
                resultSet.getTimestamp("created_at").toInstant(),
                // 读取数据库 updated_at 列转换后的业务时间并填入当前业务对象。
                resultSet.getTimestamp("updated_at").toInstant());
    }

    // 将可空数据库时间戳转换为 UTC 时刻。
    private static Instant instant(Timestamp timestamp) {
        // 空时间值保持为空，其余值转换成业务时刻或 JDBC 时间戳。
        return timestamp == null ? null : timestamp.toInstant();
    }

    // 将可空业务时刻转换为 JDBC 时间戳。
    private static Timestamp timestamp(Instant instant) {
        // 返回按“instant等于空值”选择空值或将业务对象映射为接口传输结构所得结果。
        return instant == null ? null : Timestamp.from(instant);
    }

    // 将查询列表首行包装为可选结果，空列表保持未找到。
    private static <T> Optional<T> first(List<T> values) {
        // 有结果时返回第一条记录，查无结果时返回空的 Optional。
        return values.isEmpty() ? Optional.empty() : Optional.of(values.getFirst());
    }

    // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
    private static void requireSingleRow(int updated, String entity) {
        // 当实际更新的记录数不等于1 这一固定数值时处理此分支。
        if (updated != 1) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("Expected one " + entity + " row, updated=" + updated);
        }
    }
}
