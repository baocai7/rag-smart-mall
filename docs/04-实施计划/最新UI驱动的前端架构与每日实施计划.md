# 最新 UI 驱动的前端架构与每日实施计划

> 文档版本：v1.0  
> 编制日期：2026-09-16  
> 文档角色：前端负责人、联调负责人、测试与论文证据负责人  
> UI 唯一基线：`/Users/ahs/Documents/毕设/mall-ui-prototype/`  
> 前端工程：`/Users/ahs/Documents/毕设/mall-web/`  
> 需求基线：`/Users/ahs/Documents/毕设/docs/01-任务与开题/毕业设计任务说明书.md`  
> 后端/数据库基线：`/Users/ahs/Documents/毕设/docs/04-实施计划/最新UI驱动的后端数据库审查与每日实施计划.md`  
> 计划周期：16 周、80 个工作日；不启动旧项目服务  
> 实现状态（2026-10-13）：C 端 **P0 已冻结**；交易六开关 + `VITE_USE_REAL_SEARCH_API` 可旁路真实 `/api/v1`（MSW 仍可开）。C11 RAG SSE / C10 售后与游客车合并仍待后端或 P1。B06 知识源写操作已联调（发布回滚未开放）。操作见前后端操作指南。

## 1. 文档目的与执行口径

本文件把最新 UI、需求说明书、数据库审查结论和后端 Day 01–80 计划转换成一套可执行的前端架构、页面交付矩阵、接口联调规则、测试门禁和逐日任务。它解决三个问题：

1. `mall-ui-prototype` 中的布局、配色、字段、入口和状态如何落到 Vue 组件。
2. 每个页面依赖哪类后端 API、数据库事实和权限边界，当前是否已经具备。
3. 前端每天做什么、当天交付什么、什么条件未满足时必须阻断，而不是用假数据掩盖后端缺口。

执行优先级固定为：

1. `毕业设计任务说明书.md` 决定技术路线、范围、P0/P1/P2 和验收口径。
2. `mall-ui-prototype/` 决定页面结构、视觉、交互入口和用户可见状态。
3. `最新UI驱动的后端数据库审查与每日实施计划.md` 决定 API、状态机、数据权限、迁移顺序、降级和 Gate 日期。
4. `mall-web/` 是当前实现起点；采用增量重构，不把静态 HTML 另起一套前端。

旧文档中的 Ollama、ItemCF/UserCF、用户行为协同过滤、Redis 相似商品表和支付三表强制要求不进入本计划。首页推荐只接受 `POPULAR`、`NEW`、`SCENE`、`SESSION` 来源；AI 导购通过 Spring AI + Elasticsearch 向量检索、结构化过滤、多轮槽位和 RAG 证据完成。

## 2. 已确认事实、假设与开放问题

### 2.1 已确认事实

| 编号 | 事实 | 对前端的约束 | 来源 |
|---|---|---|---|
| FACT-01 | 技术栈为 Vue 3 + TypeScript + Vite + Pinia + Vue Router + Element Plus。 | 使用 Composition API 和 `<script setup>`；新增页面不得使用 Options API。 | `mall-web/package.json`、任务说明书 |
| FACT-02 | API 统一使用 `/api/v1`。 | 禁止新增无版本业务路径；Axios 统一注入 baseURL。 | 后端计划 |
| FACT-03 | AI 流式接口为 POST + `fetch` readable stream。 | 不使用只能 GET 的原生 `EventSource`；必须支持取消、重试、重放。 | 后端计划 |
| FACT-04 | MySQL 是交易事实源；ES 是搜索/RAG 读模型；Redis 仅放短期状态。 | 前端不得直接查询数据库、ES、Redis、MinIO 或 MCP。 | 任务说明书、后端计划 |
| FACT-05 | P0 包含注册登录、商品、搜索、购物车、结算、模拟支付、订单、库存、RAG、SSE、引用/拒答和主要后台。 | P0 页面必须真实联调、可触发错误/空/权限状态并保留证据。 | 任务说明书 |
| FACT-06 | P1 包含售后换货、会话历史、知识版本、客服接管、质量评测、模型/Prompt、MCP 等。 | P0 Gate 未通过时不得挤占 P0；P1 可按最高答辩价值择一闭环。 | 后端计划 |
| FACT-07 | P2 包含隐私任务、优惠券、积分、收藏、浏览历史和搜索分析。 | 只能显示设计占位或明确“规划中”，不得连接伪造的真实账户数据。 | 后端计划 |
| FACT-08 | UI 使用 Apple-inspired neutral commerce 体系。 | 以 `mall-ui-prototype/ui-color-system.md` 为 Token 源，不沿用 README 中过时的 CLARITY 色板。 | UI 色彩文档、现有代码对比 |

### 2.2 实现假设

| 编号 | 假设 | 默认处理 | 需要确认/截止 |
|---|---|---|---|
| ASM-FE-01 | 后端在 Day 10 冻结 OpenAPI 公共 Schema、枚举和错误码。 | 前端 Day 01–10 使用临时契约和 MSW，Day 10 后以生成类型为准。 | 后端负责人 / Day 10 |
| ASM-FE-02 | 外部 Chat/Embedding 供应商在 Day 05 选定，实际模型维度可被 API 返回。 | UI 不写死供应商、模型名或向量维度；管理页读取后端档案。 | 学生/导师 / Day 05 |
| ASM-FE-03 | P0 支付为模拟支付，真实支付宝不进入验收。 | C07 只实现成功、失败、取消和幂等结果；沙箱是 P1 可选。 | 已确认 |
| ASM-FE-04 | 390px 与 1440px 是最低视觉验收宽度；后台优先桌面端。 | 关键前台流程必须双视口通过；后台 390px 只要求无关键操作丢失或有可用降级。 | 已确认 |
| ASM-FE-05 | 演示数据由后端 DB-08 提供固定 ID 和业务编号。 | 前端 MSW 数据仅用于契约开发，不得成为最终演示事实。 | 后端 / Day 08–10 |

### 2.3 开放问题与阻断

| 编号 | 问题 | 前端影响 | 阻断规则 |
|---|---|---|---|
| OQ-FE-01 | Chat API 的流式协议、模型名、上下文和限额尚未最终锁定。 | 只能用 Stub/MSW 演练 SSE，不能宣称 RAG 已完成。 | Day 05 未关闭则阻断 G1/G4 正式联调。 |
| OQ-FE-02 | Embedding 维度未实测冻结。 | 不能生成正式 ES 向量类型和商品/知识向量 DTO。 | Day 05 未关闭则阻断 Day 31 正式索引联调。 |
| OQ-FE-03 | B10、C15、C16 和部分 B12/B18 当前路由或页面不完整。 | 页面矩阵必须标为“待实现/占位”，不能算已交付。 | B10 属于 P0；其余按 P1/P2 Gate 处理。 |
| OQ-FE-04 | 现有 API、模块和组件仍直接 import `mocks/*`。 | 不能以当前构建通过证明真实联调完成。 | P0 Gate 前所有 P0 事实域移除直接 Mock 依赖。 |

## 3. 前端总体架构

### 3.1 分层与数据流

```text
Vue 页面/组件
  -> composable（页面状态、分页、SSE、表单行为）
  -> Pinia（跨页面状态：认证、购物车摘要、AI 运行态）
  -> domain API adapter（DTO、请求取消、错误映射）
  -> Axios / fetch POST SSE
  -> Spring Boot /api/v1
  -> MySQL 交易事实、Elasticsearch 搜索/RAG、Redis 短期状态、MinIO 文件
```

前端永远不直连 MySQL、Elasticsearch、Redis、MinIO 或 MCP。页面展示的是后端聚合 DTO；价格、库存、支付、订单状态、权限和引用来源均由服务端决定。页面可以决定“怎么显示”，不能决定“是否有权操作”或“成交金额是多少”。

### 3.2 推荐目录

```text
mall-web/src/
├── app/                    # 启动、全局错误、初始化、遥测
├── api/
│   ├── http.ts             # Axios、刷新单飞、错误/trace 解析
│   ├── assistant.ts        # POST SSE 客户端与事件解析
│   └── domains/            # auth/catalog/search/cart/order/knowledge/support/admin
├── assets/styles/          # tokens.css、base.css、Element Plus bridge
├── components/
│   ├── common/             # loading/empty/error/permission/degraded/upload
│   ├── commerce/           # product-card/cart-line/order-timeline
│   ├── admin/              # page-header/filter-bar/data-table
│   └── ai/                 # message/citation/refusal/tool-result/status
├── composables/            # usePagination/useQueryState/useAsyncTask/useSseChat
├── layouts/                # AuthLayout/PortalShell/AccountShell/AdminShell
├── modules/                # 按业务域组织页面，不按单个 HTML 复制
├── router/                 # 路由树、元数据、守卫、深链
├── stores/                 # auth/cartBadge/assistantUi；不缓存服务端列表
├── types/                  # 生成 DTO 适配类型、枚举、UI-only 类型
├── mocks/                  # MSW handlers 与固定演示夹具，仅开发期
└── tests/                  # unit/component/contract/e2e/fixtures
```

### 3.3 应用壳与布局

| 壳 | 使用页面 | 布局责任 |
|---|---|---|
| `AuthLayout` | A01、A02、B00 | 居中表单、错误摘要、返回入口、窄屏安全边距。 |
| `PortalShell` | C01–C12、C15、C16 | 64px 顶栏、搜索、分类、AI、购物车、账户、Footer；移动端折叠导航。 |
| `AccountShell` | C13、C14 | 个人中心侧栏/内容区；390px 时侧栏转为水平滚动或选择器。 |
| `AdminShell` | B01–B26 | 220px 侧栏、56px 顶栏、面包屑、页面标题、角色菜单、固定操作区。 |

实现原则：路由组件全部懒加载；路由守卫集中在 `router.beforeEach`；权限显隐只是体验优化，后端 401/403 才是安全边界；页面不能在 `onMounted` 中重复实现登录判断。

### 3.4 状态所有权

| 状态 | 所有者 | 生命周期 | 禁止事项 |
|---|---|---|---|
| access token、当前用户、角色 | `auth` Pinia | 内存；刷新后由 refresh Cookie 恢复 | 不写 `localStorage`；不把 token 放 URL。 |
| refresh token | 后端 HttpOnly Cookie | 服务端会话生命周期 | 前端 JS 读取、打印、持久化。 |
| 购物车数量摘要 | `cartBadge`/`cart` Pinia | 跨页；以 API 回包校正 | 不以本地数量作为库存或金额事实。 |
| AI 当前会话、SSE 状态 | `assistantUi` + `useSseChat` | 当前页面/会话 | 不把长文本和长期偏好只放 Redis 或浏览器。 |
| 列表、详情、表单草稿 | 页面 composable | 页面生命周期 | 不把所有服务端列表塞进全局 Store。 |
| URL 筛选、排序、分页 | Router query | 可分享、可返回 | 不仅存在组件临时变量。 |

## 4. UI 设计系统落地

### 4.1 Token 唯一来源

实现以 `/Users/ahs/Documents/毕设/mall-ui-prototype/ui-color-system.md` 为准，并在 `mall-web/src/assets/styles/tokens.css` 建立同名语义 Token。现有 `--brand`、`--action`、`--ai` 的暖灰/海石蓝/橙色 CLARITY 体系与最新稿不一致，必须在 FE-FND-003 收口，组件中禁止直接写颜色 Hex。

| 语义 | Token/值 | 使用边界 |
|---|---|---|
| 主文字 | `--ink: #1D1D1F` | 标题、价格、主正文。 |
| 次文字 | `--ink-2: #515154` | 参数、说明、订单辅助信息。 |
| 弱文字 | `--muted: #86868B` | 时间、占位、弱元信息。 |
| 页面底色 | `--bg: #F5F5F7` | 页面画布、浅灰分区、输入区域。 |
| 内容面 | `--surface: #FFFFFF` | 商品区、列表、对话主区。 |
| 分隔线 | `--line: #D2D2D7` | 表单边界、列表分隔。 |
| 主操作 | `--cta: #0071E3` | 主按钮、链接、发送、焦点。 |
| 主操作悬停/按下 | `#0077ED` / `#006EDB` | 只用于交互状态。 |
| 弱信息 | `--cta-soft: #E8F2FF` | AI/信息提示的弱背景，不与主 CTA 抢层级。 |
| 错误 | `#C2413B` + `#FCE9E7` | 错误文本/背景；不能只用红色边框表达。 |
| 待处理 | `#A66A16` + `#FFF4DC` | 库存紧张、待处理。 |

视觉约束：

- 使用系统字体栈，中文优先 `-apple-system, BlinkMacSystemFont, "SF Pro Text", "PingFang SC", "Noto Sans SC", sans-serif`；正文不小于 14px，辅助文字不小于 12px。
- 内容最大宽度 1240px，桌面左右留白约 32–48px，移动端 16px；间距使用 4/8/16/28/48/80px 级数。
- 默认圆角 6px，较大容器最多 10–12px；不把每一行包成独立浮动卡片，不使用大面积渐变、彩色光晕或“AI 生成感”图标。
- 图标统一使用 Element Plus/Lucide 风格的线性图标；图标按钮必须有可见 Tooltip 或 `aria-label`，不使用 emoji 充当功能图标。
- 商品媒体、头像、插画预留固定宽高或 `aspect-ratio`，避免异步加载造成 CLS；首屏 hero 只加载必要图片，下面内容懒加载。

### 4.2 页面布局规则

| 页面组 | 布局决策 |
|---|---|
| 首页/分类/搜索 | 单一内容列 + 商品栅格；筛选在桌面侧栏/顶部，在移动端使用抽屉；空结果给重置和 AI 导购入口。 |
| 商品详情 | 左侧媒体、右侧购买信息；SKU/库存/CTA 同一信息层级；AI 问答从商品上下文打开 C12 抽屉。 |
| 购物车/结算/订单 | 内容与摘要双列；移动端摘要下移，提交按钮固定但不遮挡焦点；金额由服务端 DTO 展示。 |
| 个人中心 | 无框文字导航 + 内容面；当前项使用浅灰选中，不使用彩色侧栏。 |
| AI 助手 | 白色对话主区 + 浅灰会话/状态区域；流式状态、停止、重试、引用、拒答必须可见。 |
| 管理端 | 页面标题/筛选/表格/分页层次清楚；表格移动端转卡片或可控横滚；高风险操作二次确认。 |

### 4.3 UI 质量验收

采用 UI Pro Max 规则：对比度至少 4.5:1；触控目标至少 44×44px；默认移动优先、无横向溢出；表单有真实 label、字段级错误和提交反馈；错误摘要出现后聚焦摘要标题；异步列表保持稳定骨架；流式文本逐步呈现，不用长时间 spinner；`aria-live` 只播报有意义的状态变化。

## 5. 页面、路由与交付矩阵

状态含义：`已落地` 表示 Vue 组件存在，不代表真实 API 已联调；`占位` 表示只能作为视觉壳；`待建` 表示需新增路由或组件；`P2` 不进入 P0 验收。

### 5.1 消费者端与账户端

| ID | 原型 | Vue 路由/组件 | 后端事实/API | 优先级 | 当前状态 | 计划 |
|---|---|---|---|---|---|---|
| A01 | `login.html` | `/login` → `LoginPage` | auth login/refresh | P0 | 已按原型填页，开发期 MSW | Day 12–15 替换真实认证 |
| A02 | `register.html` | `/register` → `RegisterPage` | auth register | P0 | 已按原型填页，开发期 MSW | Day 11–15 |
| C01 | `index.html` | `/` → `HomePage` | home recommendations/catalog | P0 | 已按原型填页，推荐走领域 API | Day 20 |
| C02 | `category.html` | `/category` → `CategoryPage` | categories/products/search | P0 | 已按原型填页；浏览走 `GET /products`（可真实旁路） | Day 34–35 |
| C03 | `search.html` | `/search` → `SearchPage` | hybrid search | P0 | 真实旁路可开（Day34D；可选 mode）；MSW 仍可演示 503 | Day 34–35 |
| C04 | `product.html` | `/product/:id` → `ProductDetailPage` | product/SKU/media/stock | P0 | 已按原型填页，下架 404，加购走购物车 API | Day 20 |
| C05 | `cart.html` | `/cart` → `CartPage` | cart lines/selection | P0 | 已按原型填页，失效项隔离，金额为展示估算 | Day 21–25 |
| C06 | `checkout.html` | `/checkout` → `CheckoutPage` | preview/create order | P0 | 已按原型填页，金额来自服务端预览，提交后不自动支付 | Day 23–25 |
| C07 | `pay-result.html` | `/pay-result/:id` → `PayResultPage` | mock payment | P0 | 已按原型填页，显式 mock-pay | Day 26–27 |
| C08 | `orders.html` | `/orders` → `OrderListPage` | owner orders | P0 | 已按原型填页，账户侧栏 | Day 25 |
| C09 | `order-detail.html` | `/orders/:id` → `OrderDetailPage` | order/shipment/timeline | P0 | 已按原型填页，全宽进度与金额快照 | Day 25、58 |
| C10 | `after-sale.html` | `/orders/:id/after-sale` → `AfterSalePage` | after-sale/files | P1 | 页面已填；正式 API 尚未开放；当前只开放与 DB 约束一致的 `RETURN_REFUND` / `REFUND_ONLY`，换货待 DB-02 | Day 61 起 |
| C11 | `assistant.html` | `/assistant` → `AssistantPage` | session/chat/stream | P0 | 已按原型填页，SSE + 导购检索 | Day 48–50 |
| C12 | 商品详情 AI 抽屉 | `AssistantDrawer` | product context + SSE | P0 | 已按原型接上，详情页打开抽屉并带 productId | Day 49–50 |
| C13 | `account.html` | `/account` → `AccountPage` | account aggregate | P0 | 已按原型填页，P2 资产占位 | Day 15、25 |
| C14 | `addresses.html` | `/account/addresses` → `AddressPage` | address owner CRUD | P0 | 已按原型填页，开发期 MSW | Day 15 |
| C15 | `sessions.html` | `/account/sessions` → `SessionsPage` | sessions/messages | P1 | 已按原型填页，本机会话列表 | Day 51 或 Day 65 后 |
| C16 | `privacy.html` | `/account/privacy` → `PrivacyPage` | consent/privacy job | P2 | 已全景对齐；支持个人数据打包下载导出、7 天注销冷静期闭环与换绑流程 | 已落地 |

### 5.2 管理端

| ID | 原型 | Vue 路由/组件 | 后端事实/API | 优先级 | 当前状态 | 计划 |
|---|---|---|---|---|---|---|
| B00 | `admin/login.html` | `/admin/login` → `AdminLoginPage` | admin auth | P0 | 已落地，仍有 mock | Day 12–15 |
| B01 | `admin/index.html` | `/admin` → `AdminDashboardPage` | role aggregate/health | P0 | 已落地 | Day 56 |
| B02 | `admin/catalog.html` | `/admin/catalog/categories` | category/brand/attribute | P0 | 已落地 | Day 16、57 |
| B03 | `admin/products.html` | `/admin/catalog/products` | product query/publish | P0 | 已落地 | Day 17、57 |
| B04 | `admin/product-edit.html` | `/admin/catalog/products/:id/edit` | product/SKU/media | P0 | 已落地 | Day 17–20 |
| B05 | `admin/index-sync.html` | `/index-sync` | product index job/outbox | P0 | 真实联调（列表/详情/重试；worker 未宣称） | Day 33、35 |
| B06 | `admin/knowledge.html` | `/knowledge/sources` | knowledge source list | P0 | 真实联调（创建/元数据/绑商品/启停；发布回滚未开放） | Day 36–42 |
| B07 | `admin/knowledge-jobs.html` | `/knowledge/jobs` | parse/index task | P0 | 真实联调（列表/详情/重试；worker 未宣称） | Day 37–40 |
| B08 | `admin/knowledge-versions.html` | `/knowledge/versions` | version list + upload | P1 | 真实联调（列表+上传+分块预览）；发布/停用/回滚为状态门禁骨架（API 未开放） | Day 41–42、65 后 |
| B09 | `admin/fulfillment.html` | `/fulfillment/queue` | fulfillment queue | P0 | 真实联调 | Day 29–30、58 |
| B10 | `admin/shipping.html` | `/fulfillment/shipping` | shipment/carrier + events | P0 | 真实联调（ship + events；mock-events 可选） | Day 30 |
| B11 | `admin/inventory.html` | `/fulfillment/inventory` | inventory/ledger | P0 | 真实联调 | Day 28、58 |
| B12 | `admin/exceptions.html` | `/fulfillment/exceptions` | exception/transfer | P1 | 已落地：三态流转（OPEN/PAUSED/RESOLVED）、缺货与物流异常处理 | Day 61 后 |
| B13 | `admin/returns.html` | `/fulfillment/returns` | return receipt | P1 | 已落地：审核通过门禁、质检结论（完好/破损/损耗）与库位登记 | Day 61 后 |
| B14 | `admin/inbox.html` | `/cs/inbox` | support queue | P0 | 已落地：单活动工单互斥锁（0/1）、多维优先级与脱敏摘要 | Day 59 |
| B15 | `admin/takeover.html` | `/cs/takeover` | takeover/messages | P1 | 已落地：四角色会话流、AI暂停、说明书知识引用注入与办结交还AI | Day 60 后 |
| B16 | `admin/faq.html` | `/cs/faq` | FAQ CRUD/publish | P0 | 真实联调：对接 `/admin/cs/faqs` 完整 CRUD 与单 ACTIVE 版本发布 | Day 59 |
| B17 | `admin/feedback.html` | `/cs/feedback` | feedback/issue | P1 | 已落地：用户点踩工单反馈标注（5大根因归类）与知识库/Prompt联动 | Day 60 后 |
| B18 | `admin/quality.html` | `/cs/quality` | trace/retrieval/eval | P1 | 已落地：时间窗口切换、四大核心KPI、离线评测进度与降级自愈流水 | Day 60 后 |
| B19 | `admin/golden-set.html` | `/cs/golden-set` | eval case/run | P1 | 已落地：版本冻结基准题库、基准案例表、自动化评测调度与归因 | Day 66–70 |
| B20 | `admin/users.html` | `/system/user-roles` | users/roles | P0 | 真实联调（按 userId 指派；无用户列表） | Day 14、60 |
| B21 | `admin/settings.html` | `/governance/settings` | model call budget | P0 | 已接入真实每日模型调用预算查询（Chat & Embedding 额度进度条） | Day 60 |
| B22 | `admin/models.html` | `/governance/models` | model/prompt profile | P1 | 已接入真实模型档案列表与 Prompt 模板/版本草稿创建/激活流转 | Day 60 |
| B23 | `admin/mcp.html` | `/governance/mcp` | MCP allowlist/policy | P1 | 已接入 ACTIVE 注册表只读查询与参数策略展示 | Day 60 |
| B24 | `admin/health.html` | `/governance/health` | health/tasks/cache | P0 | 已接入健康快照（Actuator+MySQL/Redis/ES）与告警查询/状态流转 | Day 60 |
| B25 | `admin/audit.html` | `/governance/audit` | audit/trace | P0 | 已接入审计查询和高危导出申请确认流程 | Day 60 |
| B26 | `admin/analytics.html` | `/governance/analytics` | search log aggregate | P2 | 已接入搜索分析与按日趋势查询（HMAC脱敏指纹合规） | P2，已落地 |

## 6. API、SSE 与后端数据联调契约

### 6.1 REST 约定

- 所有业务请求使用 `/api/v1`；默认列表 `page=1&pageSize=20`，最大 100；会话、审计、任务和消息使用 opaque `cursor` + `limit`。
- 成功创建返回 201；删除返回 204；校验失败 422；状态/唯一冲突 409；未登录 401；越权 403；本人资源可用 404 隐藏存在性；依赖故障 503 并携带 `Retry-After`。
- 统一成功数据或错误结构。前端适配器只解包一次，不允许页面直接读取 Axios 原始响应。
- 金额按 Decimal 字符串展示；时间按带时区 ISO 8601 解析并以 Asia/Shanghai 展示；前端不得用浮点重新计算成交金额。
- 创建订单必须生成并复用 `Idempotency-Key`；按钮禁用只是体验保护，不能替代服务端幂等。

### 6.2 认证与会话

1. access token 仅存内存；refresh token 由后端以 `HttpOnly + Secure + SameSite` Cookie 管理。
2. Axios 拦截器实现刷新单飞：同一时间只有一个 refresh 请求，其他 401 请求排队；刷新失败清理内存状态并安全携带 `returnUrl` 跳转登录。
3. 登录、注册、刷新和 Cookie 端点遵循 CSRF 契约；前端不把 CSRF token 写进 URL 或日志。
4. `returnUrl` 只允许站内绝对路径且拒绝 `//`，管理员回跳限定 `/admin` 前缀。

### 6.3 SSE 事件契约与状态机

请求：`POST /api/v1/assistant/chat/stream`，使用 `fetch`、`ReadableStream`、`TextDecoder` 和 `AbortController`。事件顺序：

```text
accepted -> status* -> token* -> citations? -> toolCalls? -> done | error
```

每个事件必须含 `id/type/seq/traceId/data`。客户端需：

- 跨 chunk 缓冲完整 SSE 帧，正确处理 UTF-8 中文和多行 data；
- 以 `id` 去重、以 `seq` 防乱序，终态只能出现一次；
- 支持 `Last-Event-ID` 重放，断线提示“可重试/不可恢复”的真实状态；
- 支持停止生成、页面卸载取消、心跳超时和重试退避；
- 状态归并为 `IDLE → CONNECTING → RETRIEVING → TOOL_CALLING? → GENERATING → COMPLETED/DEGRADED/FAILED/CANCELLED`；终止后忽略晚到事件；
- 引用只展示本次回答实际返回的 `sourceFile/page/productId`，不自行补链接；无证据时展示拒答和普通搜索/商品页入口。

### 6.4 降级行为

| 依赖 | 前端表现 | 禁止行为 |
|---|---|---|
| MySQL | 交易页面显示重试/稍后再试并保留表单上下文。 | 用旧本地金额、库存或订单状态冒充成功。 |
| Elasticsearch | 搜索页显示“搜索服务暂时不可用”、traceId 和分类入口。 | 静默扫描 MySQL 或展示过期索引当作实时结果。 |
| Redis | 已签发 access token 的普通只读可继续；登录/AI 新请求快速失败。 | 因限流缓存丢失而无限放开登录和 AI。 |
| MinIO | 上传进度、失败、重试和签名过期清晰可见。 | 把本地文件名当成可访问 URL。 |
| Chat/Embedding | AI 显示 `MODEL_QUOTA_EXHAUSTED`、503/504 或降级状态，给普通搜索入口。 | 伪造模型回答、引用或向量维度。 |
| MCP | 工具失败以结构化状态显示；静态知识继续可用。 | 用 ES 旧库存/价格冒充实时工具结果。 |

## 7. 安全与隐私前端落地

| 风险 | 前端强制规范 | 验证方式 | 优先级 |
|---|---|---|---|
| Token 泄露 | 禁止 localStorage/sessionStorage 保存 access/refresh token；禁止 URL、console、错误上报包含 token。 | 静态扫描、浏览器存储检查、日志抽样。 | 高 |
| XSS/Markdown | AI 输出和商品富文本默认纯文本或经可信 Markdown + DOMPurify 清洗；禁止 `v-html` 直渲染模型原文。 | 恶意 `<script>`、事件属性、javascript URL 用例。 | 高 |
| CSRF/越权 | Cookie 请求带 CSRF 契约；路由守卫只做体验；每次详情/操作处理 401/403/404。 | 跨 Origin、换用户 ID、换角色请求测试。 | 高 |
| 注入 | 表单字段按后端白名单提示长度/格式；不把用户输入拼到 URL 路径、MCP schema 或 HTML。 | 特殊字符、超长、模板表达式和 JSON 注入测试。 | 高 |
| 文件上传 | 前端限制扩展名、MIME、大小（默认 20MB）、数量和图片尺寸；服务端校验结果必须覆盖前端判断。 | PDF/DOCX/HTML/TXT、伪造 MIME、超限、损坏文件。 | 高 |
| 敏感信息 | 手机号、地址、订单收货信息按 API 脱敏结果展示；截图、错误上报和 trace 面板不显示密钥。 | 页面截图和日志关键词扫描。 | 高 |
| 依赖漏洞 | 锁定 package-lock，CI 执行 npm audit/SCA；升级需构建和视觉回归。 | CI 依赖扫描，禁止高危未豁免。 | 中 |
| 错误暴露 | 只展示稳定错误码、用户消息和 traceId；不展示 Java 堆栈、SQL、上游 Key。 | 模拟 500/503/504 页面与网络响应检查。 | 高 |

## 8. 性能、可访问性与响应式

### 8.1 性能预算

- 路由组件全部动态导入；ECharts、富文本编辑器和管理端重组件按需加载。
- 首屏只加载首屏商品/插画，下面图片使用 `loading="lazy"`、WebP/AVIF 和 `srcset`；商品卡固定媒体比例。
- 搜索输入防抖 250–300ms，旧请求 Abort；列表分页默认 20，超过 100 禁止一次拉全量；长会话消息按游标分页，必要时虚拟化。
- 避免 N+1：个人中心聚合接口一次返回摘要；页面并行请求时局部错误隔离，不能重复请求同一资源。
- 目标指标：首屏关键页面 CLS < 0.1；P0 列表 API p95 由后端基线确定，前端记录首字节、渲染完成和交互延迟；SSE 记录首 token、总时长、取消和重试率。
- 静态资源开启压缩和长期缓存；带 hash 的构建资产使用 immutable，HTML 不长缓存。

### 8.2 可访问性

- 文本与背景对比度至少 4.5:1；焦点使用至少 2px 可见 outline，不能被 sticky header/footer 遮挡。
- 所有输入拥有真实 label、`aria-describedby` 字段错误和提交反馈；失败提交先聚焦错误摘要，再保留字段级错误。
- 图标按钮至少 44×44px，具备 `aria-label`；动态购物车数量使用一个有意义的 `role=status`，不把每个数字都设为 live region。
- 键盘可完成搜索、筛选、抽屉、对话、表单和管理表格；抽屉打开后焦点进入、关闭后回到触发按钮。
- 支持 `prefers-reduced-motion`；动画不影响输入和流式内容阅读。

## 9. Mock 移除与联调策略

### 9.1 允许使用 Mock 的范围

MSW/固定夹具只用于 Day 01–10 契约开发、页面视觉回归和可重复错误状态。Mock 必须与 OpenAPI 字段、错误码、枚举和 SSE 事件一致，并明确 `MOCK_ONLY`。不得在最终演示环境通过 `localStorage` 假装订单、库存、知识版本或登录事实。

### 9.2 按域移除顺序

| 域 | 当前问题 | 移除日 | 完成条件 |
|---|---|---:|---|
| auth | `auth.ts` 有 mock token，登录页调用 `loginMock` | Day 15 | access 内存 + refresh Cookie + 401/403/429 测试。 |
| catalog/recommend | 首页、分类、搜索、详情直接 import `demo-data` | Day 20/35 | 真实 catalog/search/recommend API；推荐来源仅四种。 |
| commerce | `commerce.ts` 接 `commerce-db`，C07 `mockPay` | Day 25/27 | cart/preview/order/payment API 和幂等通过。 |
| knowledge | 知识页面接 `knowledge-db` | Day 40 | source/job/chunk API、异步进度和失败重试。 |
| assistant | 默认 `buildMockSseBody`、页面文案写“Mock SSE” | Day 50 | 外部 Chat + POST SSE + 引用/拒答/降级可复现。 |
| fulfillment/support/platform | 管理模块接各类 `*-db` | Day 60 | P0 管理接口、RBAC、审计和健康页面无 Mock 事实。 |

## 10. 前端每日实施计划（与后端 Day 01–80 对齐）

规则：每天至少产出一个可审阅的代码/契约/测试/证据项；“完成”必须满足当日验收，不以页面能打开为准。后端依赖未通过时，前端只做隔离的 Stub、契约测试或文档，不绕过阻断继续堆页面。

### 第 1 周：基线、盘点和设计系统

| Day | 前端任务 | 当日交付与验收 |
|---:|---|---|
| 01 | 冻结 UI、任务书、后端 v1.2 和现有 `mall-web`；建立页面/路由/API/表/测试追踪表。 | `FE-TRACE-001` 初版；标记页面已落地/占位/待建和 P0/P1/P2。 |
| 02 | 按 Apple neutral UI 重读原型；核对 Token、壳、页面间距、颜色和图标；清点旧 CLARITY Token。 | UI Token 差异清单；确认 `ui-color-system.md` 为唯一视觉来源。 |
| 03 | 对齐 OpenAPI 草案、错误码、分页、金额、时间、枚举和 owner 规则；定义 TypeScript adapter 接口。 | `contracts/` 草案；每个领域有请求/响应/错误示例。 |
| 04 | 设计目录结构、路由元数据、Pinia ownership、MSW handlers、SSE 状态机和测试分层。 | 架构 ADR、状态机图、测试目录和 mock 边界。 |
| 05 | 与后端确认 OQ-01/OQ-02、模型维度、SSE 事件、模型费用和降级契约；完成前端路由盘点。 | OpenAPI/SSE/枚举差异清单；未关闭项明确阻断。 |

### 第 2 周：工程底座与通用能力

| Day | 前端任务 | 当日交付与验收 |
|---:|---|---|
| 06 | 清理依赖、配置 TS strict、路径别名、构建与基础 lint/type check；补前端安全依赖。 | `npm run build`、类型检查和依赖扫描通过。 |
| 07 | 建立 `.env.example`、`VITE_API_BASE=/api/v1`、MSW 启停开关和本地夹具版本。 | 无密钥入库；真实/Mock 模式可明确切换。 |
| 08 | 实现统一错误组件、traceId、错误码映射、loading/empty/error/403/404/degraded 状态。 | 通用状态组件单测；所有状态不白屏。 |
| 09 | 实现设计 Token、Element Plus bridge、Portal/Auth/Admin 壳基础布局和响应式断点。 | 核心壳在 1440/390px 截图对齐原型。 |
| 10 | 实现 Axios、fetch SSE 接口骨架、OpenAPI 类型生成、架构测试；完成 G1 前端检查。 | 无未版本 `/api/`；SSE 字段和枚举契约冻结；CI 通过。 |

### 第 3 周：认证、账户与 RBAC

| Day | 前端任务 | 当日交付与验收 |
|---:|---|---|
| 11 | 对接注册表单、密码复杂度、手机号/用户名规范化、重复账号和字段错误。 | A02 成功/重复/非法输入状态可演示；错误聚焦字段。 |
| 12 | 对接登录、失败计数、锁定、429 倒计时和账号枚举防护。 | A01/B00 真实错误码映射；不显示后端堆栈。 |
| 13 | 实现 access 内存态、refresh 单飞、退出、CSRF 请求头和安全回跳。 | refresh 轮换/失败/重放测试；不使用 localStorage token。 |
| 14 | 接入角色/权限元数据、后台菜单裁剪、403 页面和最后管理员保护反馈。 | CUSTOMER/CS/WAREHOUSE/OPS/ADMIN 路由测试。 |
| 15 | C13/C14 对接资料、地址 owner API；完成移动端账户和地址表单。 | 他人地址 404；A01/A02/C13/C14 无 Mock；G1 账户子门通过。 |

### 第 4 周：目录、商品、SKU 与媒体

| Day | 前端任务 | 当日交付与验收 |
|---:|---|---|
| 16 | B02 分类树、品牌、属性字典接真实 API；处理树无环/引用阻断提示。 | 分类编辑、启停用、删除错误可复现。 |
| 17 | B03/B04 商品列表、草稿、乐观锁冲突、分页、筛选 URL 化。 | 409 冲突刷新后不覆盖他人修改。 |
| 18 | SKU 规格组合、价格字符串、可售状态和详情 CTA 状态。 | 重复规格组合/不可售原因显示正确。 |
| 19 | 封装上传组件：MIME/大小/hash、进度、取消、失败重试、签名过期。 | 非法/超限文件不上传；焦点和错误可访问。 |
| 20 | C01–C04/B02–B04 真实联调；移除 catalog/demo-data 依赖。 | 商品发布后列表/详情可追踪；P0 商品域无 Mock。 |

### 第 5 周：购物车、结算与订单

| Day | 前端任务 | 当日交付与验收 |
|---:|---|---|
| 21 | C05 加购、查询、选择、数量、失效项和购物车摘要。 | 下架/缺货冲突保留在行内；不伪造库存。 |
| 22 | 数量更新防抖/串行、删除、批量选择、空车和重试。 | 数量限制 1–99；服务端回包覆盖本地金额。 |
| 23 | C06 结算预览、地址/SKU/价格/库存差异、previewToken 过期。 | 预览过期 409 有明确回购物车动作。 |
| 24 | 建单 Idempotency-Key、按钮防连点、同 hash 重放、不同 hash 冲突。 | `IDEMPOTENCY_REPLAY` 展示原订单；无重复订单。 |
| 25 | C08/C09 订单列表/详情、owner 隔离、状态操作和时间线；移除 commerce mock。 | 他人订单 404；C05/C06/C08/C09 交易子门通过。 |

### 第 6 周：模拟支付、库存与履约

| Day | 前端任务 | 当日交付与验收 |
|---:|---|---|
| 26 | C07 对接模拟支付成功、失败、取消和幂等；刷新恢复订单状态。 | 三种支付 UI 可复现；不依赖路由 state。 |
| 27 | 取消、库存释放、确认收货的竞态反馈；统一状态字典。 | 状态冲突 409 可恢复；不重复释放提示。 |
| 28 | B11 库存现存/预占/可售、调整表单和流水前后对比。 | 负数/原因缺失为字段错误；按仓库权限显示。 |
| 29 | B09 待履约队列、领取/拣货按钮和最小 PII 脱敏。 | 非授权仓库数据不可见；状态变化后移出队列。 |
| 30 | 新增 B10 发货/物流 Vue 页面并联调 C07/B09/B10/B11。 | 支付→履约→发货可重复演示；G2 前端闭环通过。 |

### 第 7 周：Elasticsearch 商品搜索

| Day | 前端任务 | 当日交付与验收 |
|---:|---|---|
| 31 | 对接索引 mapping/维度运行值，完善搜索 DTO 和过滤枚举。 | 未锁维度时页面显示配置未就绪，不假装可用。 |
| 32 | C02/C03 接入商品 ES 文档字段、联想、结构化筛选和排序。 | 分类/品牌/价格/可售条件与 API 一致。 |
| 33 | B05 同步任务、版本、单项重建、全量确认和轮询退避。 | 任务终态停止轮询；高风险全量操作需确认文本。 |
| 34 | 搜索结果分页、RRF 来源摘要、请求取消和返回条件保持。 | 输入防抖；旧请求不会覆盖新查询。 |
| 35 | 无结果与 ES 故障态、分类入口、重试按钮；移除 search/catalog mock。 | ES 停机不降级扫 MySQL；G3 搜索子门前端通过。 |

### 第 8 周：知识文件与索引任务

| Day | 前端任务 | 当日交付与验收 |
|---:|---|---|
| 36 | B06 知识来源、版本 hash、状态、商品绑定和筛选。 | 列表状态与后端字典一致；失败可跳详情。 |
| 37 | B07 上传受理、sourceId/jobId、进度轮询、离开页面不取消后台任务。 | 2 秒受理与异步处理分离；进度稳定不跳动。 |
| 38 | 解析文件类型/页码/标题/错误展示和损坏文件 FAILED 状态。 | PDF/DOCX/HTML/TXT 样本均有结果。 |
| 39 | 分块预览、chunk hash、页码引用、重试和批次错误。 | 同文件 chunk 编号稳定；引用可定位。 |
| 40 | B06/B07 对接真实知识 API，移除 knowledge mock。 | 知识页面具备 loading/empty/error/failed/retry；G3 知识子门通过。 |

### 第 9 周：知识发布与 RAG 检索

| Day | 前端任务 | 当日交付与验收 |
|---:|---|---|
| 41 | 新增 B08 版本时间线、发布/停用/回滚交互骨架，绑定任务终态。 | 非法状态按钮不出现；旧引用有提示。 |
| 42 | B06/B07/B08 发布流程、失败重试、分块预览和状态刷新。 | ACTIVE 只能由服务端确认；无本地乐观成功。 |
| 43 | C03/C11 RAG 检索状态、候选召回摘要和引用模型适配。 | BM25/kNN/RRF 结果字段可显示但不泄露内部查询。 |
| 44 | 拒答、证据不足、冲突知识、topK/阈值提示和普通搜索入口。 | 无证据不显示具体商品参数/政策结论。 |
| 45 | citation/retrieval hit 展示、黄金集初版页面夹具和论文设计素材。 | 每条引用可定位文件/页码/商品；G3 前端证据归档。 |

### 第 10 周：Spring AI、Prompt 与 SSE

| Day | 前端任务 | 当日交付与验收 |
|---:|---|---|
| 46 | 读取模型档案/未配置状态；AI 页面不写死供应商、模型或维度。 | 未配置返回 503 时有配置未就绪提示。 |
| 47 | AI 输出清洗、Prompt 注入输入提示、不可信工具结果隔离和 citation 分区。 | 恶意文档、HTML、链接、指令覆盖测试通过。 |
| 48 | 会话创建、消息序号、owner/guest 隔离、当前会话恢复。 | C11 新建/继续会话；并发序号不重复。 |
| 49 | 完成 POST SSE 事件解析、token 增量、状态条、停止按钮。 | 每事件有 id/type/seq/traceId/data；终态一次。 |
| 50 | 断线重连、Last-Event-ID、心跳、取消、降级、C04 抽屉联调。 | C11/C12 不再默认 Mock SSE；G4 SSE 证据包含 traceId。 |

### 第 11 周：多轮向量 AI 导购

| Day | 前端任务 | 当日交付与验收 |
|---:|---|---|
| 51 | C11/C12 导购槽位 chips、预算、品类、场景、规格、排除品牌展示。 | 槽位来源标注为当前对话/显式偏好，不宣称行为学习。 |
| 52 | 发送、槽位补全、解析失败转普通搜索和输入恢复。 | 模型解析失败不白屏；用户可继续输入。 |
| 53 | 候选卡、硬条件、可售状态、比较表和商品深链。 | 候选均满足后端硬条件；价格/库存不本地推导。 |
| 54 | 有限轮次、reset、候选不足追问、Redis 丢失/过期状态。 | 达到上限有候选或无结果；短期状态丢失可重新开始。 |
| 55 | Top-3 理由、引用、反馈和 C04/C11/C12 联调；清除所有 CF 文案。 | 每条理由有证据；G4 导购和论文实现素材完成。 |

### 第 12 周：P0 管理端和角色闭环

| Day | 前端任务 | 当日交付与验收 |
|---:|---|---|
| 56 | B01 角色化工作台、待办、健康和仓库范围。 | CUSTOMER/运营/仓储/客服/管理员视图不同且可解释。 |
| 57 | B03–B07 商品/知识查询、重试、高风险确认和表格状态。 | P0 管理主链可从 UI 完成；无静默失败。 |
| 58 | B09–B11 履约、发货、库存并发状态和 409 恢复。 | 重复发货/负库存/跨仓越权可验证。 |
| 59 | B14/B16 咨询只读队列、FAQ CRUD/发布、索引状态联动。 | 客服只见脱敏摘要；FAQ 发布后状态可见。 |
| 60 | B20/B21/B24/B25 真实联调；清除 P0 管理 mock；补 B22/B23 设计骨架。 | P0 管理无 Mock；401/403/409/503 可触发；G5 前端通过。 |

### 第 13 周：P0 收敛与条件 P1

| Day | 前端任务 | 当日交付与验收 |
|---:|---|---|
| 61 | P0 页面/API/表/测试追踪复核；按 DB-02 决定 C10 换货显示或隐藏；补 B12/B13 选定范围。 | 所有 P0 有代码和测试证据；无半开放 enum。 |
| 62 | 认证、CSRF、XSS、注入、越权、文件、日志脱敏 UI 用例补漏。 | 高危用例全绿；页面不泄露堆栈/敏感信息。 |
| 63 | MySQL/ES/Redis/MinIO/模型/MCP 故障态联调。 | 每种故障有稳定错误码、retry/普通入口和 traceId。 |
| 64 | 搜索、订单、AI 首 token、bundle、CLS、列表渲染和缓存失效基线。 | 性能问题登记到模块并关闭；无大响应冻结页面。 |
| 65 | P0 Gate：1440/390 视觉、状态、API、权限、E2E 和证据审查；选择 C15 或 C10 最小 P1。 | P0 全绿才进入实验；未完成 P1 写入延期清单。 |

### 第 14 周：实验、部署候选与实施验收

| Day | 前端任务 | 当日交付与验收 |
|---:|---|---|
| 66 | 冻结黄金集、搜索查询集、模型/Prompt/索引版本；实现 B19 最小夹具或离线结果查看。 | 数据集版本和 UI 展示一致；20% 复核记录可追溯。 |
| 67 | 为 BM25/纯向量/混合实验准备筛选、运行状态、结果表和导出截图。 | Recall@5、MRR/NDCG、无结果率和延迟字段不缺失。 |
| 68 | 为引用/拒答/Prompt 注入/首 token 实验准备状态和错误样例展示。 | 失败样例可关联 messageId/traceId。 |
| 69 | 为单轮/多轮导购准备槽位、候选、轮次和完成率结果视图。 | 不把 UI 统计当客观指标；来源字段可追踪。 |
| 70 | 生成实验截图、空环境部署候选验收清单和论文实验章前端素材。 | G7 证据可复查；构建产物和环境变量清单齐全。 |

### 第 15 周：系统验收与论文初稿

| Day | 前端任务 | 当日交付与验收 |
|---:|---|---|
| 71 | 全角色、商城、RAG、安全、并发、降级系统回归。 | 无 P0 缺陷；每个失败场景关联测试编号。 |
| 72 | Playwright 关键路径、1440/390 截图、键盘/焦点/对比度、大响应检查。 | 无关键溢出、遮挡、假数据和不可访问表单。 |
| 73 | 空环境启动、Flyway/demo seed/ES alias/MinIO 初始化和恢复演练。 | 不依赖浏览器 localStorage 旧数据；前端一条命令可构建。 |
| 74 | 汇总页面截图、组件图、路由图、接口图、SSE 状态机和实现章节素材。 | 论文图表与实际 UI/API/trace 一致。 |
| 75 | 论文初稿和演示脚本走查；提交问题单并冻结 P2。 | 问题有严重度、负责人、截止日；不再扩范围。 |

### 第 16 周：阻断修复、定稿与答辩

| Day | 前端任务 | 当日交付与验收 |
|---:|---|---|
| 76 | 只修复系统/论文阻断项；重跑受影响的组件、契约、E2E 和视觉测试。 | 修复可追踪；不引入新功能范围。 |
| 77 | 冻结 OpenAPI 类型、路由表、数据库字典引用、部署和操作说明。 | 文档、枚举、页面、接口和实现一致。 |
| 78 | 根据导师反馈修订 UI 截图、论文图表、引用和实验数字。 | 每项结论可回到原始数据、traceId 或文献。 |
| 79 | 完整演练注册→搜索→导购→加购→结算→模拟支付→履约→AI 拒答/降级；准备离线截图。 | 连续演示成功；外部模型不可用时仍能解释系统状态。 |
| 80 | 冻结代码、构建包、截图、PPT、演示脚本、测试报告和复现说明。 | G9 通过；不再临时添加页面、颜色或推荐算法。 |

## 11. 前端 Gate 与 Definition of Done

### 11.1 Gate 对照

| Gate | 日期 | 前端必须具备 |
|---|---:|---|
| G1 数据/依赖/契约 | Day 10 | 路由和 API 追踪、Token、壳、错误/权限组件、`/api/v1`、SSE 公共字段、类型生成、CI。 |
| G2 商城闭环 | Day 30 | A/C 端注册到模拟支付、订单、库存、履约和 B10 页面可重复演示；交易域无 Mock。 |
| G3 搜索/知识 | Day 45 | C02/C03/B05–B08（按 P0/P1 边界）状态齐全；无结果与依赖故障可验证；引用可定位。 |
| G4 RAG/导购 | Day 55 | C04/C11/C12 POST SSE、引用、拒答、停止、重试、多轮槽位和向量候选；无 CF/Ollama 文案。 |
| G5 P0 管理端 | Day 60 | B01–B07、B09–B11、B14、B16、B20–B21、B24–B25 与角色权限真实联调。 |
| G6 P0 正式验收 | Day 65 | 安全、并发、性能、降级、1440/390、可访问性、E2E 和页面/API/表追踪全绿。 |
| G7 实验/部署候选 | Day 70 | 实验结果视图、截图证据、空环境构建与配置清单。 |
| G8 初稿 | Day 75 | 系统回归、视觉回归、论文初稿和演示脚本一致。 |
| G9 最终交付 | Day 80 | 构建包、测试报告、截图、PPT、脚本和复现说明冻结。 |

### 11.2 单页面完成定义

页面只有同时满足以下条件才标记 `Verified`：

1. 布局、Token、文案、图标和主要交互与对应原型一致；桌面 1440px、前台移动 390px 无关键溢出。
2. 路由元数据、登录要求、角色和数据范围正确；深链、返回和 404 可用。
3. 不直接 import `mocks/*`；所有业务事实来自 `/api/v1` 或 POST SSE；金额、库存和权限不由前端推导。
4. loading、empty、error、401/403、404、409、429、503/504 或适用的降级状态可触发且可恢复。
5. 单元/组件/契约测试通过；P0 关键路径有 Playwright E2E；关键截图和 traceId 归档。
6. 表单有 label、字段错误、错误摘要和焦点管理；图标按钮有标签；动态状态可被辅助技术理解。

## 12. 交付证据与目录约定

```text
mall-web/
├── src/                         # 生产前端代码
├── tests/unit|component|contract # 前端测试
├── tests/e2e                    # Playwright 关键路径
├── contracts/                   # OpenAPI/SSE 快照与生成类型
└── evidence/                    # 不提交密钥和 PII
    ├── screenshots/{day}/{page}/
    ├── traces/{day}/{traceId}.json
    ├── api/{day}/{case}.json
    ├── performance/{day}/
    └── accessibility/{day}/
```

每条证据至少记录：日期、页面 ID、环境、用户角色、请求方法/路径、响应码或 SSE 终态、traceId、截图视口、数据集/模型/Prompt 版本和测试编号。截图必须使用脱敏演示数据；禁止把 access token、手机号、完整地址、API Key、模型原文密钥写入证据。

## 13. 风险登记

| ID | 风险 | 触发条件 | 缓解 | 责任人/截止 |
|---|---|---|---|---|
| RISK-FE-01 | 后端 OpenAPI 或枚举晚冻结导致返工。 | Day 10 仍有路径/字段争议。 | Day 03 建草案；Day 05 记录差异；Day 10 后只走变更请求。 | 前后端 / Day 10 |
| RISK-FE-02 | Mock 长期存在，演示被误认为真实联调。 | P0 页面仍 import `mocks/*`。 | 按域设移除日；CI 扫描 P0 目录中的 mock import。 | 前端 / Day 60 |
| RISK-FE-03 | 模型或 Embedding 配额/维度不稳定。 | 探针失败、维度变化或配额耗尽。 | `MODEL_QUOTA_EXHAUSTED`、普通搜索入口、版本化索引；不自动换供应商。 | 后端/前端 / Day 05 |
| RISK-FE-04 | 过早开发 P1 页面挤占商城闭环。 | Day 60 前 P0 缺陷未清。 | G6 前禁止扩 P1；Day 65 仅选一个最小 P1。 | 项目负责人 / Day 65 |
| RISK-FE-05 | UI 颜色/图标重新漂移回旧 AI 风格。 | 组件出现多主色、渐变、emoji 或不一致圆角。 | Token 审查、视觉回归、UI checklist；禁止组件内 raw hex。 | UI 负责人 / 每个 Gate |
| RISK-FE-06 | 外部依赖故障让交易页面不可用。 | ES/Redis/模型/MinIO 故障注入失败。 | 页面级降级、交易与 AI 隔离、重试和 traceId；Day 63 验证。 | 前后端 / Day 63 |
| RISK-FE-07 | 页面状态不完整造成白屏或错误操作。 | 只有 success/loading，无 empty/error/403/409/503。 | 通用状态组件 + 页面 DoD + Playwright 故障夹具。 | 测试负责人 / Day 65 |

## 14. 最终结论

`mall-ui-prototype` 可以作为唯一 UI 实现基线，现有 `mall-web` 可以继续使用，但必须按领域增量改造：先修复 Token、壳、认证、API 客户端和状态组件，再按后端 Day 11–60 的顺序完成商城、搜索、知识、RAG、SSE 和 P0 管理端联调。当前“Vue 页面存在”不等于“项目完成”，主要未完成项是：真实 API 替换 Mock、B10 独立页面、C15/C16 路由、B12/B18 等 P1 页面、POST SSE 生产联调、权限/降级/可访问性证据。

只要遵守 G1→G9 的门禁，数据库现有 75 张表和后端技术路线能够支撑本前端计划；P1/P2 表或页面缺口不会被前端假数据掩盖。最终验收以“原型视觉一致 + `/api/v1`/SSE 契约一致 + 后端权限与状态为事实 + 测试和 trace 证据齐全”为准。
