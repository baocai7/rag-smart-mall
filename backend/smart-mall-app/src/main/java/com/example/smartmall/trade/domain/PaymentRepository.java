// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;

// 定义模拟支付记录、本人订单校验与已支付状态更新的数据访问契约。
public interface PaymentRepository {

    // 检查账号当前是否具有支付本人订单的权限。
    boolean canPayOwnOrder(long actorId);

    // 检查账号当前是否具有读取本人订单的权限。
    boolean canReadOwnOrder(long actorId);

    // 查询该幂等键对应的历史处理记录。
    Optional<PaymentRecord> findByIdempotencyKey(String idempotencyKey);

    // 读取本人订单最近一次模拟支付记录。
    Optional<PaymentRecord> findLatestOwnedByOrder(long userId, long orderId);

    // 检查订单编号是否属于该用户。
    boolean ownedOrderExists(long userId, long orderId);

    // 锁定属于当前用户的订单并读取状态和版本。
    Optional<PayableOrder> lockOwnedOrder(long userId, long orderId);

    // 保存本次模拟支付尝试及请求摘要。
    void insertPayment(NewPayment payment);

    // 按预期版本将待支付订单更新为已支付。
    boolean markOrderPaid(long orderId, int expectedVersion, Instant paidAt);

    // 保存订单状态变更的审计日志。
    void insertStatusLog(PaymentStatusLog statusLog);

    // 封装支付事务锁定的本人订单金额状态和版本。
    record PayableOrder(
            // 声明记录编号。
            long id,
            // 声明订单业务号。
            String orderNo,
            // 声明当前状态。
            String status,
            // 声明应付金额。
            BigDecimal payableAmount,
            // 声明已付金额。
            BigDecimal paidAmount,
            // 声明数据版本号。
            int version) {
    }

    // 封装需持久化的模拟支付尝试。
    record NewPayment(
            // 声明记录编号。
            long id,
            // 声明支付业务号。
            String paymentNo,
            // 声明订单编号。
            long orderId,
            // 声明当前状态。
            String status,
            // 声明金额。
            BigDecimal amount,
            // 声明防止重复处理的幂等键。
            String idempotencyKey,
            // 声明模拟渠道交易编号。
            String externalTxnNo,
            // 声明用于比较幂等请求的摘要。
            byte[] requestHash,
            // 声明模拟支付响应码。
            String responseCode,
            // 声明支付成功时间。
            Instant paidAt) {
    }

    // 封装支付成功后订单状态日志的数据。
    record PaymentStatusLog(
            // 声明记录编号。
            long id,
            // 声明订单编号。
            long orderId,
            // 声明操作账号编号。
            long actorUserId,
            // 声明本次操作原因。
            String reason,
            // 声明本次操作的链路追踪编号。
            String traceId) {
    }
}
