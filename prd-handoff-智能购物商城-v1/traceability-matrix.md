# 需求端到端追踪矩阵（v1.1 修订稿）

## 1. 追踪链

`BR -> UR/UC/US -> FR/NFR/IR/DATA/BRULE/CON -> TC/验收 -> 切片/契约/页面`

本矩阵先覆盖首期核心链路；新增需求必须在提交 `CR` 时补充对应行。

## 2. 业务目标与追踪

| BR | 业务目标 | UR/UC | FR/NFR/IR/DATA/CON | TC/验收 | 下游交付 |
|---|---|---|---|---|---|
| BR-01 | 消费者能完成自然语言发现、理解和选购 | UR-01；UC-01/02 | M03-01~08、M07-01~07、REC-01~04 | SC-SEARCH-01/02、SC-RAG-01/02、SC-REC-01/02 | S3、S8、S11；搜索/助手/推荐契约 |
| BR-02 | 消费者能安全完成模拟交易闭环 | UR-02；UC-04 | M04-01~09、M05-02~03；BRULE-ORDER-01；CON-01 | SC-CART-01/02、SC-ORDER-01/02/03 | S4、S5；checkout-order |
| BR-03 | AI 回答可追溯且不猜测动态事实 | UR-03；UC-02/03/05 | M06-01~12、M07-03~13、MCP-01~06；NFR-AI-01 | SC-KB-01/02、SC-RAG-01/02/03、SC-MCP-01/02 | S7、S8、S10；assistant/evidence/model contracts |
| BR-04 | 用户和后台数据按权限隔离 | UR-04；UC-08/09 | M01-08~12、OPS-01~07；NFR-SEC-01 | SC-AUTH-01/02、SC-OPS-01/02、SC-FUL-02 | S1、S9；permission matrix |
| BR-05 | 推荐能力可解释并支持离线对比 | UR-05；UC-01/07 | REC-01~10、DATA-01~04；NFR-EVAL-01 | SC-REC-01/02/03、评测报告 | S11、S12；recommendation/data governance |

## 3. P0 验收覆盖

| P0 需求域 | 必须验证 | 当前证据 | 状态 |
|---|---|---|---|
| 认证和权限 | 正常登录、过期 token、越权、锁定 | spec AUTH-01；M01-01~12 | PARTIAL，需补属性 |
| 商品和搜索 | 发布/下架、过滤、无结果、ES 故障 | spec CAT/SEARCH；S2/S3 | PARTIAL，错误语义待统一 |
| 交易和库存 | 并发建单、重复幂等、金额篡改、库存不为负 | spec CART/ORDER/FUL | PARTIAL，支付契约待补 |
| 知识和 RAG | ACTIVE 版本、无证据拒答、引用定位、依赖故障 | spec KB/RAG/SSE | PARTIAL，evidence policy 待冻结 |
| 后台治理 | 配置版本、审计、健康和越权 | spec OPS | PARTIAL，操作级权限待补 |

## 4. Orphan 检查规则

- 只有页面追踪而没有业务目标的条目：标记 `ORPHAN-UI`。
- 只有功能矩阵而没有验收场景的条目：标记 `ORPHAN-FR`。
- 只有技术实现而没有用户/业务来源的条目：标记 `ORPHAN-CON`。
- 每次 Gate 复审前输出 orphan 数量和处理结论。
