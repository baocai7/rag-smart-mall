# 评审问题修订记录（v1.1）

| 评审缺陷 | 修订动作 | 产物 | 状态 |
|---|---|---|---|
| REQ-P0-01 模型契约未冻结 | 增加 provider/model/dimension/timeout/budget/region 契约，保留 OQ | PRD §20.3、`contracts/model-provider.md` | IN-REVISION |
| REQ-P0-02 需求属性不足 | 增加属性登记表、状态流转和抽样验收 | `requirements-register.md` | IN-REVISION |
| REQ-P0-03 追踪链不完整 | 建立 BR 到 FR/NFR/TC/切片矩阵 | `traceability-matrix.md` | IN-REVISION |
| REQ-P0-04 P0/P1 漂移 | 增加唯一交付包，统一推荐模块为 M12 | PRD §3.2、§15.8、`plan.md` | IN-REVISION |
| REQ-P0-05 RAG 判定不可复现 | 增加 evidence policy、黄金集分层和阈值 | `contracts/evidence-policy.md` | IN-REVISION |
| REQ-P0-06 支付契约不足 | 增加 PaymentIntent/Attempt/Callback 状态机 | `contracts/payment.md` | IN-REVISION |
| REQ-P1-02 路由责任重复 | 统一 QueryPlan 和 endpoint 责任 | PRD §20.2、contracts | PROPOSED |
| REQ-P1-03 数据生命周期缺失 | 增加同意、保留、删除、导出和哈希规则 | `data-governance.md` | IN-REVISION |
| REQ-P1-04 动态缓存不明确 | 要求按工具定义 freshness budget，订单不使用长 TTL | PRD §20.4、data-model | PROPOSED |
| REQ-P1-05 操作级权限不足 | 增加 permission_code 矩阵、并集和拒绝优先 | `permission-matrix.md` | IN-REVISION |
| REQ-P1-06 文件安全不足 | 待补扫描、资源上限、私有桶和解析隔离 | PRD §20.6；后续安全检查表 | OPEN |
| REQ-P1-07 NFR 容量不足 | 增加演示容量和恢复基线 | PRD §20.7、spec | OPEN |
| REQ-P1-08 外部接口摘要 | 增加模型、支付、证据、SSE 契约 | `contracts/` | IN-REVISION |
| REQ-P1-09 编号漂移 | 推荐模块改为 M12，保留旧条目 ID 稳定性说明 | PRD §3.1、§15.8 | IN-REVISION |
| REQ-P1-10 错误语义不一 | 统一订单资源隐藏、ES 503、SSE 重连规则 | `contracts/sse-reconnect.md` | IN-REVISION |
| UI-REV-P0-01 UI 页面需求不可追踪 | 增加 `UI-FR-*` 页面需求、来源和 `UI-TC-*` 验收映射 | `ui-function-information-architecture-plan.md` §4.3 | IN-REVISION |
| UI-REV-P0-02 推荐同意门优先级错误 | 将同意状态前置到推荐组件和 C13；C16 只承载详细隐私管理 | `ui-function-information-architecture-plan.md` §6.6 | IN-REVISION |
| UI-REV-P0-03 支付三层语义 UI 映射不足 | 增加 Intent/Attempt/Callback/Order 状态映射与当前单表适配规则 | `ui-function-information-architecture-plan.md` §6.5 | IN-REVISION |
| UI-REV-P0-04 操作级权限不足 | 增加 action/resource/scope/audit_required 高风险操作表 | `ui-function-information-architecture-plan.md` §4.4 | IN-REVISION |
| UI-REV-P1-01～06 页面优先级、功能遗漏、游客购物车、SSE、原型和降级不足 | 明确页面内功能优先级，增加 B26、SSE 映射和五个走查场景 | `ui-function-information-architecture-plan.md` §4、§6、§7.11 | IN-REVISION |
| UI-PROTOTYPE-01 缺少可走查的低保真页面 | 建立前台购物、AI 助手、后台运营三域交互原型，并形成页面功能冻结基线 | `low-fidelity-prototype-functional-baseline.md`、交互式原型 | DRAFT-FOR-WALKTHROUGH |
| UI-HIFI-01 Figma 与插图同步规则缺失 | 安装官方 Figma skills，建立 C 端高保真页面、组件、插图资产和 Figma-to-Vue 交接方案；明确插图不得后补 | `figma-high-fidelity-customer-design-plan.md` | FIGMA-READY-BUT-NOT-CONNECTED |

## 当前结论

已完成的是“修订设计和约束落地”，不是“导师/项目负责人批准”。在 OQ-01/OQ-03、模型维度、交付包和 P0 验收证据关闭前，Gate 仍为 `REVISE`。
