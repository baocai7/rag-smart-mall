# RAG 智能购物商城前端开发任务拆分与推进方案

> 文档视角：前端开发工程师
> 编制日期：2026-08-07
> 执行周期：16 周
> 依据文档：[UI 设计说明书](/Users/ahs/Documents/毕设/docs/07-UI设计/rag_smart_mall_ui_design.md)、[产品需求说明书](/Users/ahs/Documents/毕设/docs/02-需求与产品/rag_smart_mall_product_requirements.md)、[软件需求规格说明书](/Users/ahs/Documents/毕设/docs/02-需求与产品/rag_smart_mall_srs.docx)、[项目功能分配方案](/Users/ahs/Documents/毕设/docs/02-需求与产品/rag_smart_mall_function_allocation.md)、[技术方案](/Users/ahs/Documents/毕设/docs/03-架构与技术方案/rag_smart_mall_technical_plan.md)

## 1. 审阅结论与前端范围

### 1.1 当前状态

当前工作区包含完整的技术、需求、UI、数据库和项目分配文档，但尚未发现 `package.json`、`vite.config.*` 或 `src/` 等前端工程文件。因此前端工作需要从工程初始化、设计系统和接口契约开始，不能直接进入页面联调。

项目经理分配给前端的工作包为：

| 工作包 | 范围 | 页面数量 | 主要责任 |
|---|---|---:|---|
| W01 前台 Portal | A01-A02、C01-C16 | 18 | 商城浏览、交易、个人中心、AI 助手、正常/加载/空态/错误态和移动端主流程。 |
| W02 后台 Admin UI | B00-B25 | 26 | 商品、知识、履约、客服、平台治理页面及基于 RBAC 的菜单和路由。 |
| 前端横切工作 | 全部页面 | 44 | 设计系统、路由、鉴权、REST/SSE 客户端、错误处理、上传、测试、可观测性和答辩演示。 |

前端只通过 Spring Boot REST/SSE API 访问业务能力，不直连 MySQL、Elasticsearch、MinIO 或 MCP。金额、库存、订单状态以业务 API 为准；ES 结果只用于搜索展示，MCP 结果必须显示来源和时间戳。

### 1.2 优先级执行口径

| 级别 | 前端执行口径 | 允许延期范围 |
|---|---|---|
| P0 | 必须完成真实接口联调、异常态、权限态和主链路 E2E，答辩环境可重复演示。 | 不允许因 P1/P2 工作延期。 |
| P1 | P0 稳定后接入，必须保持接口和页面降级兼容，不破坏商城与 RAG 主链路。 | 可缩减筛选项、图表维度和批量操作。 |
| P2 | 仅在第 15-16 周有剩余容量时实现。 | 可不进入最终版本。 |

当前文档存在一处优先级冲突：SRS 的 `SCOPE-003` 将三个 MCP 工具写为 P0，而产品需求、UI 设计和项目经理方案均将 MCP 增强排在 P1。前端以项目经理最新分配为执行基线：先完成 RAG-only 的 SSE、引用与拒答，MCP 结构化结果和 B23 策略页在第 11-13 周接入。SRS 应同步修订该范围标签，避免验收口径冲突。

### 1.3 前端范围控制

- 必须实现：32 个 P0 页面、统一页面状态、前台移动端主流程、后台桌面端、REST/SSE 契约、RBAC、核心 E2E。
- 主链路稳定后实现：11 个 P1 页面或增强状态，包括售后、会话历史、知识回滚、客服接管、质量评测和 MCP。
- 仅储备：C16 账号注销与隐私页面。
- 不实现：真实支付 SDK、真实退款、复杂推荐、多租户、多智能体、开放 SQL/Shell/任意 URL 工具、后台完整移动办公。

## 2. 前端技术与架构决策

### 2.1 技术栈冻结

| 能力 | 明确决策 | 使用边界 |
|---|---|---|
| 框架 | Vue 3.5 + TypeScript 5 + Vite 6 | 全量使用 Composition API 和 `<script setup>`；禁止新增 Options API 页面。 |
| 路由 | Vue Router 4 | 前台、个人中心和后台使用独立路由树；路由元信息声明登录、角色和权限点。 |
| 组件库 | Element Plus | 表单、表格、分页、对话框、抽屉和上传；主题变量覆盖 UI 设计 Token。 |
| 状态管理 | Pinia | 仅管理跨页面状态：认证、购物车摘要、用户偏好、AI 会话运行态；服务端列表不长期缓存到全局 Store。 |
| REST | Axios | 统一基础地址、超时、Bearer Token、刷新队列、响应解包、错误码和 traceId。 |
| SSE | 原生 `fetch` + `ReadableStream` + `TextDecoder` | `POST /api/assistant/chat/stream` 不能使用原生 EventSource；使用 `AbortController` 停止生成和页面卸载清理。 |
| 契约 | OpenAPI + `openapi-typescript` | 后端契约冻结后生成 DTO 类型；页面不得自行定义同名但结构不同的接口模型。 |
| Mock | MSW | 在真实接口未完成时模拟成功、空态、401/403、409、429、503/504 和 SSE 事件序列。 |
| 单元/组件测试 | Vitest + Vue Test Utils | 覆盖 Store、API 错误映射、SSE 解析器、状态机和关键表单。 |
| 端到端测试 | Playwright | 覆盖 390px 与 1280px，执行交易、RAG、知识入库和权限路径。 |
| 富文本 | WangEditor Vue 适配层 + DOMPurify | 只用于 B04 商品详情编辑；保存前限制长度，展示时清洗 HTML。 |
| 图表 | Apache ECharts | 仅用于 P1 的 B18 质量报表，按需加载，避免进入首屏主包。 |

### 2.2 目录与职责边界

```text
src/
├── app/                 # 应用启动、路由、全局错误、权限初始化
├── api/                 # 生成类型、Axios 实例、按领域封装 API
├── assets/styles/       # Token、Element Plus 主题、全局响应式规则
├── components/common/   # Loading/Empty/Error/Confirm/Trace/Upload 等通用组件
├── components/ai/       # 消息流、状态条、引用、工具结果、反馈
├── layouts/             # PortalShell、AccountShell、AdminShell、AuthLayout
├── modules/             # auth/catalog/search/cart/order/knowledge/support/admin
├── stores/              # auth、cartBadge、assistant、uiPreference
├── composables/         # usePagination/usePermission/useSseChat/useAsyncTask
├── router/              # portal/account/admin 路由与守卫
├── mocks/               # MSW handlers、固定演示数据、SSE mock
├── types/               # UI-only 类型、错误码和状态字典
└── tests/               # unit/component/e2e fixtures
```

页面组件负责交互和展示，领域 API 模块负责请求，Pinia 负责跨页面状态。权限显隐只改善体验，后端 401/403 才是最终安全边界。任何页面不得直接拼接对象存储地址、MCP JSON-RPC 或 ES 查询。

### 2.3 必须先实现的通用机制

1. **认证刷新单飞**：同一时间只允许一个刷新请求，其余 401 请求排队；刷新失败统一清理会话并携带 `returnUrl` 跳转登录。
2. **Token 存储**：access token 仅保存在内存；refresh token 推荐由后端放入 `HttpOnly + Secure + SameSite` Cookie，前端不写入 `localStorage`。该契约必须在第 2 周冻结。
3. **统一错误映射**：根据 SRS 的 `ERR-001` 至 `ERR-017` 显示字段错误、登录跳转、无权限、冲突刷新、缺货、限流倒计时、依赖降级和 traceId。
4. **请求幂等**：创建订单时生成并复用 `Idempotency-Key`；按钮防连点不能替代服务端幂等。收到 `IDEMPOTENCY_REPLAY` 时展示原订单结果。
5. **统一分页**：前端显示页码从 1 开始，默认 `size=20`、最大 100；统一解析 `total/page/size/items`。
6. **时间与金额**：时间按带时区 ISO 8601 解析并展示为 Asia/Shanghai；金额始终按字符串/Decimal 展示，禁止 JavaScript 浮点自行计算成交金额。
7. **SSE 状态机**：`IDLE → CONNECTING → RETRIEVING → TOOL_CALLING? → GENERATING → COMPLETED/DEGRADED/FAILED/CANCELLED`；乱序事件不得直接修改已终止状态。
8. **全状态组件**：每个页面至少覆盖 loading、empty、error、403、404；依赖故障页面显示重试和 traceId，禁止白屏或静默退回假数据。

## 3. 前端子任务拆分

任务编号作为看板、分支、提交和验收记录的统一标识。建议分支格式为 `feature/FE-FND-001-scaffold`，实际仓库若有既定规范则以仓库规范为准。

### 3.1 FE-FND：工程基础与设计系统

| 任务 ID | 具体内容 | 技术要点/交付物 | 优先级 | 前置依赖 | 目标周次 |
|---|---|---|---|---|---:|
| FE-FND-001 | 初始化 Vue 工程 | Vite、TS strict、Vue Router、Pinia、Element Plus、路径别名、环境变量模板和构建脚本。 | P0 | 无 | 1 |
| FE-FND-002 | 代码质量基线 | ESLint、Prettier、Stylelint、类型检查、提交前检查；禁止 `any` 扩散和未处理 Promise。 | P0 | FE-FND-001 | 1 |
| FE-FND-003 | 设计 Token 与主题 | 落地 UI 文档颜色、字号、间距、圆角、阴影；覆盖 Element Plus 主色、状态色和控件高度。 | P0 | FE-FND-001 | 1 |
| FE-FND-004 | 通用状态组件 | PageLoading、Skeleton、EmptyState、ErrorState、PermissionDenied、DegradedBanner、TraceId、RetryButton。 | P0 | FE-FND-003 | 1-2 |
| FE-FND-005 | Portal/Account 壳层 | 64px 顶栏、搜索、分类、AI、购物车、账户、Footer；个人中心侧栏和 390px 移动导航。 | P0 | FE-FND-003 | 2 |
| FE-FND-006 | Admin 壳层 | 220/64px 侧栏、56px 顶栏、面包屑、页面操作区、角色化菜单和无权限回退。 | P0 | FE-FND-003 | 2 |
| FE-FND-007 | 路由和权限元数据 | 前台/账户/后台路由树、懒加载、404、登录守卫、角色/权限点守卫、`returnUrl` 白名单。 | P0 | FE-FND-005/006 | 2 |
| FE-FND-008 | REST 客户端 | Axios 实例、请求 ID、认证头、刷新队列、响应解包、超时、取消、错误映射和 traceId。 | P0 | OpenAPI 初稿 | 2 |
| FE-FND-009 | OpenAPI 类型与 API 分层 | 生成 DTO；按 auth/catalog/search/cart/order/knowledge/support/admin 分包；建立契约差异检查。 | P0 | 后端 OpenAPI | 2-3 |
| FE-FND-010 | MSW 演示与异常数据 | 覆盖 44 页面所需数据，提供成功/空态/缺货/权限/限流/依赖故障/SSE 序列。 | P0 | FE-FND-008 | 2-3 |
| FE-FND-011 | 文件上传基础 | Element Plus Upload 封装；类型/20MB 限制、进度、取消、失败重试、签名 URL 过期处理。 | P0 | 文件 API 契约 | 4-6 |
| FE-FND-012 | 字典和状态展示 | 商品、知识、订单、支付、履约、售后、AI 任务状态映射；未知状态采用安全兜底。 | P0 | SRS/字典 API | 2-3 |

### 3.2 FE-PORT：商城前台与个人中心

| 任务 ID | 页面 | 具体内容 | 技术要点 | 优先级 | 依赖 | 周次 |
|---|---|---|---|---|---|---:|
| FE-PORT-001 | A01/A02 | 登录、注册、字段校验、限流提示、密码强度、自动登录和回跳。 | 认证刷新单飞；账号唯一性校验需防抖；`returnUrl` 防开放重定向。 | P0 | FE-FND-007/008 | 2-3 |
| FE-PORT-002 | C01 | 首页品牌区、搜索入口、分类快捷条、商品栅格和 AI 入口。 | 1280px 内容区；图片懒加载；商品卡固定比例；不把推荐做成复杂算法。 | P0 | Catalog API | 3 |
| FE-PORT-003 | C02 | 分类树、品牌/价格/可售筛选、排序、分页、移动端筛选抽屉。 | URL 查询参数作为筛选事实；刷新/返回保持条件；只展示 ON_SALE。 | P0 | FE-PORT-002 | 3 |
| FE-PORT-004 | C03 | 混合搜索结果、联想、筛选、排序、分页、无结果建议和 ES 故障态。 | 输入防抖；取消过期请求；503 不得静默改为数据库结果。 | P0 | Search API | 3 |
| FE-PORT-005 | C04 | 图库、SKU 选择、价格、可售态、数量、加购/立即结算和商品上下文问答。 | SKU 组合合法性；CTA 禁用原因；价格仅展示；打开 C12 时传 `productId`。 | P0 | Catalog/Cart API | 3-4 |
| FE-PORT-006 | C05 | 购物车 CRUD、选择、数量、失效行、删除、金额提示和结算入口。 | 更新串行/防抖；服务端回包覆盖本地状态；冲突行保留并说明。 | P0 | Auth/Cart API | 4 |
| FE-PORT-007 | C06 | 地址选择、商品快照、订单预览、备注和提交订单。 | 先 `preview` 后建单；库存变化回购物车；提交期间复用幂等键。 | P0 | Address/Order API | 4 |
| FE-PORT-008 | C07 | 模拟支付成功/失败、订单号、金额和双出口。 | 重复回调展示原结果；刷新页面可通过订单详情恢复，不依赖路由 state。 | P0 | Order mock-pay API | 4-5 |
| FE-PORT-009 | C08 | 订单状态 Tab、摘要、分页和状态允许的操作。 | 操作按钮由后端状态决定；取消/确认后刷新；无权对象按 404 处理。 | P0 | Order API | 5 |
| FE-PORT-010 | C09 | 订单/支付/收货快照、状态与物流时间线、取消、确认、售后和 AI 查询入口。 | 内部备注不展示；时间线处理缺失节点；MCP 区块在 P1 渐进启用。 | P0/P1 | Order/Shipment/MCP | 5、12 |
| FE-PORT-011 | C13 | 个人中心摘要、订单待办、最近会话和功能导航。 | 并行请求局部失败隔离；无权限项不显示；不要求新增聚合 API 才能首期交付。 | P0 | User/Order/Chat API | 5 |
| FE-PORT-012 | C14 | 地址增删改、默认地址和删除确认。 | 手机/地区/长度校验；默认地址唯一结果以服务端为准；展示脱敏回包。 | P0 | Address API | 4-5 |
| FE-PORT-013 | C10 | 售后原因、订单项、说明、凭证上传和状态展示。 | 先上传获取 fileIds；超期/非法状态展示 409；无真实退款 UI。 | P1 | After-sale/File API | 11-12 |
| FE-PORT-014 | C15 | 会话列表、引用/工具摘要、删除、只读回看或继续聊天。 | 会话 owner 校验；分页；删除后清理当前会话 Store。 | P1 | Session API | 11 |
| FE-PORT-015 | C16 | 注销申请、数据保留说明和处理中状态。 | P2；禁止把前端提示当成真正删除，必须由账号状态 API 驱动。 | P2 | 注销 API | 15-16 |

### 3.3 FE-AI：RAG、SSE 与 MCP 交互

| 任务 ID | 具体内容 | 技术要点/状态 | 页面 | 优先级 | 依赖 | 周次 |
|---|---|---|---|---|---|---:|
| FE-AI-001 | POST SSE 客户端 | 解析 `event:`/`data:` 帧、跨 chunk 缓冲、UTF-8 中文、AbortController、终止和网络错误。 | C11/C12/C04 | P0 | SSE 契约 | 6-7 |
| FE-AI-002 | AI 会话状态机 | accepted、retrieval、token、citation、done、error 归并；防乱序和重复 done。 | C11/C12 | P0 | FE-AI-001 | 7 |
| FE-AI-003 | 消息流和输入 | 用户/AI 气泡、推荐问题、发送、停止、自动滚动、生成期间禁用策略。 | C11/C12 | P0 | FE-AI-002 | 7-8 |
| FE-AI-004 | 引用和拒答 | sourceFile/page/productId 引用列表、商品深链、无证据警告和澄清建议。 | C04/C11/C12 | P0 | Citation 契约 | 8 |
| FE-AI-005 | 故障与限流 | 429 `Retry-After`、模型/ES 503/504、断线、重试、DEGRADED、FAILED 和 traceId。 | C11/C12 | P0 | FE-FND-004/008 | 8-9 |
| FE-AI-006 | 抽屉上下文 | 420-480px 抽屉、商品上下文、保留问题登录回跳、页面卸载取消生成。 | C12/C04 | P0 | FE-AI-003 | 9 |
| FE-AI-007 | 反馈与历史联动 | 点赞/点踩、问题原因、messageId、会话标题和历史入口。 | C11/C15 | P1 | Feedback/Session API | 11 |
| FE-AI-008 | MCP 结构化结果 | TOOL_CALLING 状态、工具名友好映射、字段表、source/timestamp、超时降级和订单深链。 | C09/C11/C12 | P1 | M08/SSE 扩展事件 | 12-13 |

### 3.4 FE-ADM：运营与管理后台

| 任务 ID | 页面 | 具体内容 | 技术要点 | 优先级 | 依赖 | 周次 |
|---|---|---|---|---|---|---:|
| FE-ADM-001 | B00/B01 | 后台登录、角色化工作台、健康灯、待办和快捷入口。 | 独立 AuthLayout；RBAC 菜单裁剪；摘要接口局部失败不白屏。 | P0 | FE-FND-006/007 | 2、9 |
| FE-ADM-002 | B02 | 分类树、品牌表、编辑抽屉、排序和启停用。 | 树节点懒加载可选；有子级/商品引用时展示服务端阻断原因。 | P0 | Admin category/brand API | 6 |
| FE-ADM-003 | B03 | 商品列表、筛选、版本、SKU 数、状态和发布操作。 | 筛选写入 URL；乐观锁冲突后刷新；固定操作列。 | P0 | Admin product query API | 6 |
| FE-ADM-004 | B04 | 商品基础信息、富文本、品牌分类、草稿与审核。 | 表单分区校验、脏数据离开确认、DOMPurify。 | P0 | Product CRUD API | 6-7 |
| FE-ADM-005 | B04 | SKU 可编辑表、媒体上传、知识附件入口和上架校验。 | SKU 规格组合去重；金额字符串；上传失败单项重试。 | P0 | SKU/File API | 7 |
| FE-ADM-006 | B05 | MySQL/ES 版本差异、同步任务、单项重建和全量确认。 | 轮询退避；任务终态停止；全量操作输入确认文本。 | P0 | Index job API | 7-8 |
| FE-ADM-007 | B06 | 知识来源列表、状态、版本、hash、商品和任务筛选。 | 状态字典；从 FAILED 直达任务详情；列表轮询只更新可变行。 | P0 | Knowledge list API | 7 |
| FE-ADM-008 | B07 | PDF/DOCX/HTML 上传、任务进度、失败重试和分块引用预览。 | 20MB 限制；2 秒受理与异步进度分离；页面离开不取消后台任务。 | P0 | Knowledge/job API | 7-8 |
| FE-ADM-009 | B09 | 待履约订单、支付时间/仓库/优先级筛选和最小收货信息。 | 仓库数据范围；敏感信息脱敏；状态变化后移出当前队列。 | P0 | Admin order API | 8-9 |
| FE-ADM-010 | B10 | 拣货确认、承运商、物流单号和发货。 | 只允许 PAID/PICKING；提交防重复；409 后刷新状态。 | P0 | Shipment API | 9 |
| FE-ADM-011 | B11 | 库存现存/预占/可售、调整量、原因和前后对比。 | 数值边界；原因必填；不得前端直接计算最终库存。 | P0 | Inventory query/adjust API | 9 |
| FE-ADM-012 | B14 | 咨询队列、意图、满意度、知识命中、工具失败筛选和脱敏摘要。 | P0 先交只读队列及跳转，完整接管在 FE-ADM-019。 | P0 | Support queue API | 10 |
| FE-ADM-013 | B16 | FAQ 列表、新增编辑、审核态和发布。 | P0 完成基础 CRUD；发布后展示 indexJob 状态，版本增强归 P1。 | P0 | FAQ API | 10 |
| FE-ADM-014 | B20 | 用户查询、禁用、凭证重置、角色与权限分配。 | 权限树、版本冲突、最后管理员保护错误；变更后重新拉取当前权限。 | P0 | User/Role API | 9-10 |
| FE-ADM-015 | B21 | 参数、阈值、topK、SSE 超时、限流和功能开关。 | Schema 驱动校验；敏感值不回显；版本冲突不覆盖他人修改。 | P0 | Config API | 10 |
| FE-ADM-016 | B24 | 组件健康、延迟、队列积压、失败任务重试和清缓存。 | UP/DEGRADED/DOWN；定时刷新可暂停；危险操作二次确认。 | P0 | Health/Index job API | 10 |
| FE-ADM-017 | B25 | 审计筛选、分页、traceId 查询和脱敏详情。 | 只读；before/after 结构化 diff；禁止渲染敏感原文。 | P0 | Audit API | 10 |
| FE-ADM-018 | B08 | 知识版本时间线、发布、停用和回滚。 | 只允许合法状态操作；旧引用可追溯提示；任务状态联动。 | P1 | Knowledge version API | 11 |
| FE-ADM-019 | B12/B13 | 异常订单处理、转客服、暂停、退货确认和模拟入库。 | 履约/售后状态机；角色边界；提交后追加事件而非覆盖历史。 | P1 | Exception/Return API | 11-12 |
| FE-ADM-020 | B15 | 会话详情、客服接管、人工回复、AI 暂停和结束接管。 | 抢单 409；消息增量刷新/SSE；接管状态作为服务端事实。 | P1 | Takeover/message API | 11-12 |
| FE-ADM-021 | B17/B18/B19 | 反馈标注、质量图表、黄金问题集和评测运行。 | ECharts 懒加载；时间/模型筛选；评测任务轮询；PII 输入警告。 | P1 | Issue/Quality/Eval API | 11-12 |
| FE-ADM-022 | B22 | Chat/Embedding 模型档案、Prompt 版本、灰度和回滚。 | 模板编辑防注入提示；敏感配置掩码；发布/回滚二次确认。 | P1 | Model/Prompt API | 12 |
| FE-ADM-023 | B23 | MCP 白名单、JSON Schema、超时、重试、并发和脱敏字段。 | JSON Schema 编辑校验；默认只读；高风险项明确禁止或二次确认。 | P1 | MCP policy API | 12-13 |

### 3.5 FE-QA：联调、质量与交付

| 任务 ID | 具体内容 | 验证重点 | 优先级 | 依赖 | 周次 |
|---|---|---|---|---|---:|
| FE-QA-001 | 单元与组件测试 | API 解包、错误映射、权限判断、SSE 跨 chunk 解析、金额展示、状态操作矩阵。 | P0 | 对应模块 | 持续 |
| FE-QA-002 | Mock 契约回归 | OpenAPI 变更检测；Mock 字段与真实响应一致；未知枚举和缺字段可控降级。 | P0 | FE-FND-009/010 | 2-13 |
| FE-QA-003 | 商城 E2E | 注册/登录→搜索→详情→加购→预览→幂等建单→模拟支付→订单详情。 | P0 | FE-PORT P0 | 5、13 |
| FE-QA-004 | RAG E2E | accepted→retrieval→token→citation→done；无证据、模型失败、429、断线和停止生成。 | P0 | FE-AI P0 | 9、13 |
| FE-QA-005 | 后台 E2E | 商品修改→索引状态→知识上传→任务 ACTIVE→前台搜索/RAG 引用；发货链路。 | P0 | FE-ADM P0 | 10、13 |
| FE-QA-006 | 权限与安全 UI | 游客/消费者/R3-R6 路由、菜单、401 刷新、403/404、XSS 富文本、开放重定向和敏感字段。 | P0 | Auth/RBAC | 10、14 |
| FE-QA-007 | 响应式与兼容性 | Chrome/Edge 最近两个版本；1280px 完整；390px 浏览、问答和下单主流程。 | P0 | 页面完成 | 13-14 |
| FE-QA-008 | 故障与降级 | 模拟 ES/外部模型 API/MCP 不可用、签名 URL 过期、任务失败、请求超时；商城不得白屏。 | P0 | 真实环境 | 13-14 |
| FE-QA-009 | 前端性能与资源 | 路由懒加载、Element Plus 按需、图片懒加载、ECharts 分包、重复请求和内存泄漏检查。 | P1 | 构建产物 | 14 |
| FE-QA-010 | 答辩交付证据 | 固定账号/数据、演示脚本、页面截图、错误场景、traceId、构建说明和已知限制。 | P0 | 全部 P0/P1 | 14-16 |

## 4. UI 页面到任务与路由映射

### 4.1 前台页面

| 页面 | 建议路由/形态 | 主任务 | 优先级 | 计划周次 |
|---|---|---|---|---:|
| A01 登录 | `/login` | FE-PORT-001 | P0 | 2-3 |
| A02 注册 | `/register` | FE-PORT-001 | P0 | 2-3 |
| C01 首页 | `/` | FE-PORT-002 | P0 | 3 |
| C02 分类浏览 | `/categories/:categoryId?` | FE-PORT-003 | P0 | 3 |
| C03 搜索结果 | `/search` | FE-PORT-004 | P0 | 3 |
| C04 商品详情 | `/products/:productId` | FE-PORT-005、FE-AI-006 | P0 | 3-4、9 |
| C05 购物车 | `/cart` | FE-PORT-006 | P0 | 4 |
| C06 结算 | `/checkout` | FE-PORT-007 | P0 | 4 |
| C07 模拟支付结果 | `/payment/result` | FE-PORT-008 | P0 | 4-5 |
| C08 订单列表 | `/account/orders` | FE-PORT-009 | P0 | 5 |
| C09 订单详情 | `/account/orders/:orderId` | FE-PORT-010、FE-AI-008 | P0/P1 | 5、12 |
| C10 售后申请 | `/account/orders/:orderId/after-sales` | FE-PORT-013 | P1 | 11-12 |
| C11 AI 助手全页 | `/assistant` | FE-AI-001 至 005、007/008 | P0/P1 | 6-13 |
| C12 AI 助手抽屉 | 全局组件，无独立路由 | FE-AI-003/006/008 | P0/P1 | 7-13 |
| C13 个人中心 | `/account` | FE-PORT-011 | P0 | 5 |
| C14 地址管理 | `/account/addresses` | FE-PORT-012 | P0 | 4-5 |
| C15 会话历史 | `/account/conversations` | FE-PORT-014、FE-AI-007 | P1 | 11 |
| C16 账号与隐私 | `/account/privacy` | FE-PORT-015 | P2 | 15-16 |

### 4.2 后台页面

| 页面 | 建议路由 | 主任务 | 优先级 | 计划周次 |
|---|---|---|---|---:|
| B00 后台登录 | `/admin/login` | FE-ADM-001 | P0 | 2 |
| B01 工作台首页 | `/admin` | FE-ADM-001 | P0 | 9 |
| B02 分类/品牌 | `/admin/catalog/categories` | FE-ADM-002 | P0 | 6 |
| B03 商品列表 | `/admin/catalog/products` | FE-ADM-003 | P0 | 6 |
| B04 商品编辑 | `/admin/catalog/products/:id/edit` | FE-ADM-004/005 | P0 | 6-7 |
| B05 索引同步 | `/admin/catalog/index-jobs` | FE-ADM-006 | P0 | 7-8 |
| B06 知识库列表 | `/admin/knowledge` | FE-ADM-007 | P0 | 7 |
| B07 上传/任务详情 | `/admin/knowledge/jobs/:jobId` | FE-ADM-008 | P0 | 7-8 |
| B08 知识版本 | `/admin/knowledge/:sourceId/versions` | FE-ADM-018 | P1 | 11 |
| B09 待履约队列 | `/admin/fulfillment/orders` | FE-ADM-009 | P0 | 8-9 |
| B10 发货录入 | `/admin/fulfillment/orders/:id/ship` | FE-ADM-010 | P0 | 9 |
| B11 库存盘点 | `/admin/fulfillment/inventory` | FE-ADM-011 | P0 | 9 |
| B12 异常订单 | `/admin/fulfillment/exceptions` | FE-ADM-019 | P1 | 11-12 |
| B13 退货入库 | `/admin/fulfillment/returns` | FE-ADM-019 | P1 | 11-12 |
| B14 咨询队列 | `/admin/support/conversations` | FE-ADM-012 | P0 | 10 |
| B15 会话接管 | `/admin/support/conversations/:id` | FE-ADM-020 | P1 | 11-12 |
| B16 FAQ 管理 | `/admin/support/faqs` | FE-ADM-013 | P0 | 10 |
| B17 反馈标注 | `/admin/ai/issues` | FE-ADM-021 | P1 | 11-12 |
| B18 质量报表 | `/admin/ai/quality` | FE-ADM-021 | P1 | 11-12 |
| B19 黄金问题集 | `/admin/ai/evaluations` | FE-ADM-021 | P1 | 11-12 |
| B20 用户/角色权限 | `/admin/platform/access` | FE-ADM-014 | P0 | 9-10 |
| B21 系统参数 | `/admin/platform/config` | FE-ADM-015 | P0 | 10 |
| B22 模型/Prompt | `/admin/platform/models` | FE-ADM-022 | P1 | 12 |
| B23 MCP 策略 | `/admin/platform/mcp` | FE-ADM-023 | P1 | 12-13 |
| B24 健康与任务 | `/admin/platform/health` | FE-ADM-016 | P0 | 10 |
| B25 审计日志 | `/admin/platform/audit` | FE-ADM-017 | P0 | 10 |

## 5. 接口依赖与待冻结缺口

### 5.1 已明确的前端契约

- 基础路径 `/api`，统一响应包含 `code/message/data/traceId/timestamp`。
- Bearer Token；分页从 1 开始；时间带 `+08:00`；金额使用 decimal 字符串或两位小数。
- 交易主链路已定义 Auth、Catalog、Search、Cart、Order API。
- AI 主接口为 `POST /api/assistant/chat/stream`；初始事件为 accepted/retrieval/token/citation/done。
- 管理端已定义商品写入、库存调整、订单发货、知识任务、咨询队列、质量查询、用户角色、配置、健康、审计和任务接口。

### 5.2 必须在联调前补齐的契约

| 缺口 ID | 影响页面 | 当前缺口 | 前端需要的最小契约 | 截止时间 | 阻塞级别 |
|---|---|---|---|---:|---|
| FE-GAP-001 | A01/A02 | refresh token 是否由 Cookie 管理未冻结。 | Cookie 属性、刷新/退出行为、并发 401、角色/权限字段。 | 第 2 周 | P0 阻塞 |
| FE-GAP-002 | B01 | 无工作台摘要接口。 | 角色化 counts、health 摘要、权限过滤和局部错误结构；或确认前端并行调用哪些现有 API。 | 第 8 周 | P0 |
| FE-GAP-003 | B02 | 缺分类/品牌后台 CRUD。 | 列表/树、创建、修改、启停用、引用阻断错误。 | 第 5 周 | P0 阻塞 |
| FE-GAP-004 | B03/B04 | 缺后台商品列表/详情/审核动作的完整读契约。 | 管理列表、草稿详情、状态动作、版本字段和 SKU/媒体返回结构。 | 第 5 周 | P0 阻塞 |
| FE-GAP-005 | B06-B08 | 缺知识来源列表、分块预览、版本列表和回滚接口。 | sources page、chunks page、versions、activate/rollback/disable。 | 第 6 周 | P0/P1 |
| FE-GAP-006 | B09-B13 | 缺库存查询、履约队列细节、异常处理和退货入库接口。 | inventory page、exceptions、pause/transfer、return receive；状态和权限错误。 | 第 8/10 周 | P0/P1 |
| FE-GAP-007 | B15 | 只有 takeover，缺人工消息、结束接管和增量消息契约。 | conversation detail、reply、release、event stream/poll cursor、抢单 409。 | 第 10 周 | P1 |
| FE-GAP-008 | B16-B19 | FAQ 查询/发布、问题列表更新、黄金集 CRUD、评测状态/详情未完整定义。 | page/CRUD/publish/job/result 及版本字段。 | 第 10 周 | P0/P1 |
| FE-GAP-009 | B22/B23 | 缺模型/Prompt 和 MCP 策略专用 API。 | 档案/版本/灰度/回滚；工具 Schema、timeout、retry、mask、version。 | 第 11 周 | P1 |
| FE-GAP-010 | C10 | 售后凭证上传接口未定义。 | 文件上传、fileId、预览 URL、类型/大小限制和清理规则。 | 第 10 周 | P1 |
| FE-GAP-011 | C11/C12 | SSE 格式不足以覆盖 UI 状态和 P1 MCP。 | event ID、messageId、status/tool_call/tool_result/error、done 引用策略、重连/重复事件规则。 | 第 6/11 周 | P0/P1 阻塞 |
| FE-GAP-012 | 全后台 | 权限点命名与角色返回结构未列明。 | permission code 清单、路由/按钮映射、权限变更后的会话刷新规则。 | 第 2 周 | P0 阻塞 |

接口评审规则：前端可用 MSW 并行开发，但带“P0 阻塞”的契约未冻结前，相关页面不能标记联调完成。OpenAPI 一旦冻结，字段删除、类型变化和枚举重命名必须作为破坏性变更评审。

## 6. 依赖关系与开发顺序

```mermaid
flowchart LR
    FND["FE-FND 工程/设计/API 基础"] --> AUTH["FE-PORT-001 认证"]
    FND --> SHELL["Portal/Admin 壳层与路由"]
    AUTH --> PRIVATE["购物车/订单/个人中心"]
    SHELL --> CATALOG["商品浏览与后台商品"]
    CATALOG --> SEARCH["搜索/索引状态"]
    CATALOG --> CART["购物车"]
    CART --> CHECKOUT["结算/订单/支付"]
    CATALOG --> KB["知识上传/任务"]
    SEARCH --> RAG["SSE RAG 助手"]
    KB --> RAG
    RAG --> SUPPORT["客服/反馈/评测"]
    RAG --> MCP["MCP 实时结果"]
    CHECKOUT --> FULFILL["履约/物流/售后"]
    CHECKOUT --> MCP
    AUTH --> ADMIN["RBAC/配置/审计"]
    FND --> QA["单元/契约/响应式测试"]
    CHECKOUT --> E2E["商城 E2E"]
    RAG --> E2E
    KB --> E2E
    FULFILL --> E2E
    ADMIN --> E2E
    QA --> E2E
```

| 前置能力 | 被阻塞任务 | 开发策略 |
|---|---|---|
| OpenAPI/错误码 | 全部接口联调 | 第 2 周冻结 P0 DTO；未完成时只允许使用 MSW。 |
| Auth/RBAC | 购物车、订单、个人中心、全部后台 | 路由可先完成，真实权限验收必须等待后端角色/权限点。 |
| Catalog/SKU | 搜索、购物车、订单、知识绑定 | 统一 productId/skuId，前端不得创建临时业务 ID 进入真实接口。 |
| 订单预览与库存 | C06/C07/C08/C09 | 未有 previewToken 和幂等契约前不得直接从购物车创建订单。 |
| Knowledge ACTIVE 数据 | 引用和 RAG 端到端 | 可先做 SSE UI，不能将 Mock 回答作为 RAG 验收。 |
| SSE 事件协议 | C11/C12 | 解析器单测先行；协议冻结后再联调真实模型。 |
| AI trace/feedback | B14-B19 | P1 页面可先做布局，真实报表必须使用可追踪数据。 |
| MCP 工具事件 | C09/C11/C12/B23 | 最后接入；工具失败必须复用静态 RAG 降级路径。 |

## 7. 16 周推进计划

### 7.1 周计划和退出条件

| 周次 | 前端重点 | 必须完成的任务 | 周退出条件 |
|---:|---|---|---|
| 1 | 工程与视觉基线 | FE-FND-001 至 004；接口缺口评审 | 工程可构建；Token/基础状态组件有演示页面；P0 API 缺口有负责人。 |
| 2 | 双端壳、路由、认证基础 | FE-FND-005 至 010；FE-ADM-001 登录；FE-PORT-001 初版 | 双端可导航；Mock 登录可按角色裁剪菜单；REST 错误和 traceId 可展示。 |
| 3 | 商品发现链路 | FE-PORT-001 至 005 | A01/A02/C01-C04 接真实或契约一致 Mock；筛选可通过 URL 恢复。 |
| 4 | 购物车与结算 | FE-PORT-006/007/012；FE-FND-011 | 加购、改量、地址、预览、库存冲突均可演示；成交金额不由前端计算。 |
| 5 | 订单闭环 | FE-PORT-008 至 011；FE-QA-003 初版 | 注册到订单详情主链路通过；重复提交不产生第二个前端动作。 |
| 6 | 商品后台与 AI 协议 | FE-ADM-002 至 004；FE-AI-001 | 后台可维护商品基础信息；SSE parser 单测覆盖拆包/粘包/中文。 |
| 7 | SKU/索引/知识与 AI UI | FE-ADM-005 至 008；FE-AI-002/003 | 知识文件 2 秒内受理，任务可查看；Mock SSE 完整流式显示。 |
| 8 | RAG 引用与知识闭环 | FE-AI-004/005；FE-ADM-006 至 009 | 真实回答包含引用；无证据、ES/模型失败有明确状态；知识任务可重试。 |
| 9 | RAG 完整体验和履约 | FE-AI-006；FE-ADM-001 工作台、009 至 011、014 | C11/C12/C04 问答联动；仓储可发货/调库存；RBAC 基本完整。 |
| 10 | P0 后台收口 | FE-ADM-012 至 017；FE-QA-004/005 | B14/B16 基础能力、配置、健康、审计可用；P0 页面无空路由。 |
| 11 | 运营与售后 P1 | FE-PORT-013/014；FE-AI-007；FE-ADM-018 至 021 | 售后、会话、版本、接管、反馈/评测形成可演示闭环。 |
| 12 | MCP 与治理 P1 | FE-AI-008；FE-ADM-022/023；P1 联调 | 实时结果有 source/timestamp；工具超时展示 DEGRADED；策略可查看/编辑。 |
| 13 | 全链路联调 | FE-QA-002 至 005、008 | AC-E2E-001/002 可重复执行；关闭依赖不造成白屏；P0/P1 阻塞缺陷清零。 |
| 14 | 质量和交付 | FE-QA-006 至 010 | 1280/390、Chrome/Edge、权限、安全、构建分包和演示证据通过。 |
| 15 | 缓冲与冻结 | 缺陷修复；可选 FE-PORT-015 | 冻结 API/路由/状态；只修 P0/P1 缺陷，不新增高风险功能。 |
| 16 | 答辩准备 | FE-QA-010 | 固定数据、账号、脚本、截图和已知限制齐备；两条主线连续演示。 |

### 7.2 并行建议

- 若有两名前端人员：A 负责 W01/FE-PORT/FE-AI，B 负责 W02/FE-ADM；FE-FND 和 FE-QA 共同评审，禁止各自复制 API 客户端和状态组件。
- 若只有一名前端人员：严格按周计划执行；后台页面复用 `AdminListPage`、`FilterBar`、`AsyncTaskTimeline`、`VersionBadge` 和确认对话框，不逐页重新设计组件。
- 后端接口未完成不应让前端停工：用已冻结 OpenAPI + MSW 开发，但每周必须留出联调时段，避免在第 13 周集中暴露字段差异。

## 8. 完成定义与验收门槛

### 8.1 单个前端任务完成定义

任务同时满足以下条件才可标记 Done：

1. 页面结构、Token、响应式和交互符合 UI 说明书，不使用默认 Element Plus 蓝色皮肤替代设计；
2. 真实 API 或契约一致的 MSW 已接入，输入、输出、分页、时间、金额和枚举类型明确；
3. loading、empty、error、403/404 以及该功能特有的业务拒绝态均完成；
4. 401/刷新、409 冲突、429 限流、503/504 降级按统一规则处理，并可显示 traceId；
5. 关键逻辑具备 Vitest/组件测试；P0 主链路具备 Playwright 用例；
6. 不记录 JWT、密码、完整手机号/地址、模型密钥或会话 PII；富文本和外部结果经过安全渲染；
7. 页面、任务 ID、需求/API/AC 编号能追溯，代码评审和测试记录完整。

### 8.2 P0 前端验收清单

| 验收项 | 前端通过条件 | 对应任务 |
|---|---|---|
| AC-P0-01 / AC-SEARCH | 首页、分类、搜索、详情可达；筛选分页正确；下架隔离；ES 故障明确提示。 | FE-PORT-002 至 005 |
| AC-P0-02 / AC-AUTH | 消费者与 R3-R6 菜单、路由和按钮隔离；API 403 仍有正确页面反馈。 | FE-PORT-001、FE-FND-007、FE-ADM-001/014 |
| AC-P0-03 / AC-ORDER | 购物车、服务端重算、预览、幂等建单、模拟支付、列表和详情完整。 | FE-PORT-006 至 010 |
| AC-P0-04 / AC-FULFILL | 后台发货和库存调整可用，前台物流/订单状态刷新正确。 | FE-ADM-009 至 011、FE-PORT-010 |
| AC-P0-05 / AC-KB | 文件上传、进度、失败原因、重试和引用预览可见。 | FE-FND-011、FE-ADM-007/008 |
| AC-P0-06/07 / AC-RAG | 先状态、再流式文本、引用、done/traceId；无证据拒答；断线可停止。 | FE-AI-001 至 006 |
| AC-P0-08 / AC-NFR | 越权、重复提交、ES/模型故障、429/503/504 均有可操作反馈，不白屏。 | FE-FND-004/008、FE-QA-006/008 |

### 8.3 最终答辩前端演示顺序

```text
A01/A02 → C01/C03/C04 → C05/C06/C07 → C08/C09
→ C11/C12（引用、拒答、MCP 时间戳与降级）
→ B00/B01/B03/B04/B05/B06/B07
→ B09/B10/B11 → B14/B16 → B20/B21/B24/B25
```

演示过程必须至少保留一个 traceId，并准备以下故障样例：搜索依赖不可用、RAG 无证据、模型失败、MCP 超时、订单非法状态和后台无权限。这样前端交付不仅展示“页面能打开”，还能够证明权限、状态机、可解释 AI 和故障降级都已落实。

## 9. 追踪索引

| 追踪方向 | 落地位置 |
|---|---|
| 项目工作包 → 前端任务 | W01 对应 FE-PORT/FE-AI；W02 对应 FE-ADM；横切工作对应 FE-FND/FE-QA。 |
| UI 页面 → 任务 | 第 4 章覆盖 A01-A02、C01-C16、B00-B25，共 44 个页面。 |
| 任务 → API 缺口 | 第 5 章列出 FE-GAP-001 至 FE-GAP-012 及截止周次。 |
| 任务 → 排期 | 第 7 章按第 1-16 周定义交付与退出条件。 |
| 任务 → 验收 | 第 8 章映射 AC-P0、AC-AUTH、AC-SEARCH、AC-ORDER、AC-KB、AC-RAG 和 AC-NFR。 |

本方案的执行原则是：先冻结契约和通用机制，再完成商城交易主链路，随后完成 RAG 流式问答和后台知识闭环，最后接入 MCP 与运营评测。任何 P1/P2 页面不得以复制基础设施、绕过权限或牺牲 P0 异常处理为代价提前进入开发。
