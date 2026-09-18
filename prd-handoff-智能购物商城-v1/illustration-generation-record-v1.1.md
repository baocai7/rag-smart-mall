# C 端高保真插图生成与评审记录 v1.1

## 批次范围

本批沿用已确认的 Editorial Commerce + 组件化状态插图方向，补齐核心购买闭环的异常和处理中状态，不改变既有主视觉方案。

| Asset ID | 状态语义 | 构图焦点 | 复用关系 |
|---|---|---|---|
| ILL-SEARCH-DEGRADED-01 | 搜索服务暂时不可用 | 断开的索引连接 + 放大镜 | 与搜索无结果严格区分 |
| ILL-ADDRESS-EMPTY-01 | 没有收货地址 | 地址卡片 + 定位标记 | C06 地址空态 |
| ILL-CHECKOUT-EXPIRED-01 | 结算预览过期 | 订单摘要 + 刷新时钟 | C06 重新确认 |
| ILL-PAYMENT-PROCESSING-01 | 支付处理中 | 支付凭证 + 进度时钟 | 与成功/失败共享凭证基准 |
| ILL-PAYMENT-FAILED-01 | 支付失败 | 支付凭证 + 返回路径 | 仅替换状态层 |
| ILL-ORDERS-EMPTY-01 | 暂无订单 | 空订单凭证 + 购物袋 | C09 订单中心空态 |
| ILL-LOGISTICS-EMPTY-01 | 暂无物流更新 | 包裹 + 静止路线节点 | C09 物流辅助态 |
| ILL-AFTERSALE-PROCESSING-01 | 售后处理中 | 售后凭证 + 处理时钟 | C09 售后辅助态 |
| ILL-AI-HUMAN-HANDOFF-01 | 转人工 | 智能节点 + 客服节点 | C12 恢复路径 |

## 统一生成约束

```text
premium editorial commerce illustration
flat vector / collage hybrid
warm off-white background
deep blue-green ink linework
restrained teal intelligence accent
small burnt-orange action accent
soft paper grain
no text, no logo, no watermark
no prices, inventory, order numbers or dynamic facts
no robot face, no purple gradient, no glassmorphism
```

本批实际交付为原创 SVG，遵循同一套 `#F6F4F1 / #1D4E5F / #0F766E / #C2410C` 色彩职责；SVG 内只保留可读的状态隐喻，动态标题、说明、traceId 和操作按钮由 Vue 页面渲染。

## 评审结论

- 每张图只有一个主要状态焦点，未混入网络故障、空结果和拒答等相邻语义。
- 支付处理中与失败沿用 `ill-payment-result.svg` 的凭证位置和轨迹结构，便于在 Penpot/Figma 建立状态变体。
- 所有画布为 `480×320`（3:2），Hero 以外的插图在移动端按 `width: min(100%, 280px)` 展示，保留主对象并预留标题与恢复操作空间。
- 资产已登记到 `mall-web/src/assets/illustrations/manifest.json`，并接入 `EmptyState` / `ErrorState` 及 C 端对应页面。
