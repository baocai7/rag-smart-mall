# Delivery Plan

## 1. Sequencing

| Slice | Weeks | Deliverable | Depends on | Exit condition |
|---|---:|---|---|---|
| S1 | 1-2 | 工程底座、认证、RBAC、Flyway、Docker | none | 新环境可启动，登录和权限拒绝可复现 |
| S2 | 2-3 | 分类、品牌、商品、SKU、媒体 | S1 | 已发布商品可通过 API 和前台查看 |
| S3 | 3-4 | ES product 索引、关键词/向量搜索 | S2 | 搜索过滤、分页、无结果状态通过 |
| S4 | 4-5 | 购物车、地址、结算预览 | S1,S2 | 失效 SKU 和库存冲突被阻止 |
| S5 | 5-6 | 订单、库存预占、模拟支付 | S4 | 幂等建单、金额快照、支付状态通过 |
| S6 | 6-7 | 履约、物流 Mock、库存调整 | S5 | PAID 到 SHIPPED 到 COMPLETED 可演示 |
| S7 | 7-9 | MinIO、文档解析、分块、Embedding、知识索引 | S2,S3 | ACTIVE 知识可检索，失败可重试 |
| S8 | 9-11 | Spring AI RAG、SSE、引用、拒答 | S3,S7 | 20 条黄金问题可重复回答和引用 |
| S9 | 10-11 | 后台任务、模型/Prompt 配置、审计、健康 | S1,S7,S8 | 管理员可治理且越权被拒绝 |
| S10 | 11-12 | 三个只读 MCP 工具 | S5,S6,S8 | 动态结果带时间戳，超时和越权安全降级 |
| S11 | 12-13 | AI 导购、行为埋点 | S3,S8 | P1-Required 导购主线可对比；ItemCF 仅在 P1-Optional 时间窗口交付 |
| S12 | 13-14 | 客服、FAQ、反馈、黄金集评测和答辩材料 | S7,S8,S9 | 运营闭环、指标和演示脚本齐备 |

## 2. Definition of done

每个切片同时满足：页面正常/加载/空态/错误/无权限状态完成；API 校验、错误码和权限完成；数据库/ES/Redis 契约一致；至少一个成功、一个拒绝、一个依赖失败场景可复现；具备 traceId 和必要指标；需求、场景、切片可追踪。

模型和 Embedding 配置在 S7 开始前必须完成 OQ-01/OQ-02 的确认；未确认时只能完成接口适配和 Mock，不得创建正式向量索引。P1-Required 与 P1-Optional 的边界以 `PRD.md §3.2` 为准。

## 3. Change control

新增页面、接口、字段或外部工具必须登记需求 ID、优先级、依赖和验收场景。涉及订单、库存、权限、Prompt、MCP Schema 的变更必须同步更新 `spec.md`、`data-model.md`、对应契约和 `slices.json`。P0 未完成前不接受 P2 需求进入实现。
