# 模拟支付与支付预留契约（v1.1）

## 1. 本期范围

本期只实现模拟支付，不接入真实资金渠道、退款和对账。接口使用供应商无关的状态模型，为未来替换保留兼容边界。

## 2. 实体

| 实体 | 必要字段 |
|---|---|
| PaymentIntent | `id`、`orderId`、`ownerId`、`amountMinor`、`currency`、`status`、`createdAt`、`expiresAt` |
| PaymentAttempt | `id`、`intentId`、`idempotencyKey`、`provider`、`requestedAmountMinor`、`status`、`failureCode`、`createdAt` |
| PaymentCallback | `callbackId`、`intentId`、`attemptId`、`amountMinor`、`eventType`、`receivedAt`、`signatureState`、`processedAt` |

金额必须使用最小货币单位（人民币为分）；客户端金额、用户 ID 和状态不能作为事实来源。

## 3. 状态机

```text
PaymentIntent: CREATED -> PROCESSING -> SUCCEEDED
                         -> FAILED / EXPIRED
Order: PENDING_PAYMENT -> PAID
      PENDING_PAYMENT -> PAYMENT_FAILED / CANCELLED
```

只有金额、订单归属和当前状态全部校验通过时，`SUCCEEDED` 才能推进订单到 `PAID`。重复成功回调返回原处理结果，不重复扣库存或写状态。

## 4. 验收

- 同一 `Idempotency-Key` 重复提交 10 次只创建一个支付尝试。
- 同一回调重复 10 次只推进一次订单状态。
- 篡改金额、订单归属、货币或已过期 intent 均返回业务错误。
- 支付超时关闭订单时幂等释放库存预占并追加状态日志。
