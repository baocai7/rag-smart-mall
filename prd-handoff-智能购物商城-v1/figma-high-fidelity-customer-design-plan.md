# 智能购物商城 C 端高保真 UI 与 Figma 执行方案

## 1. 结论与当前能力边界

### 1.1 是否可以使用 Figma

可以采用 Figma 作为高保真 UI 的目标交付工具。当前已安装 OpenAI 官方 Figma skills：

- `figma-use`：Figma Plugin API 的读写规则、增量构建、节点校验和错误恢复。
- `figma-create-new-file`：创建新的 Figma Design 文件。
- `figma-generate-design`：依据描述或代码，使用设计系统组件组装页面。
- `figma-generate-library`：建立变量、文本样式、效果样式和组件库。
- `figma-create-design-system-rules`：把 Vue 3 项目的组件、样式和资产规则固化为 Figma-to-code 规范。

但“安装 skill”不等于“已连接 Figma”。当前会话没有可调用的 Figma MCP 工具，也没有目标 Figma 文件 key，因此本轮不伪造 Figma 文件、节点 ID 或完成状态。连接建立后，必须先运行只读发现，再按 `figma-generate-library` 的阶段检查点逐步创建。

### 1.2 适用范围

本方案只规划消费者端（C 端）高保真设计。后台页面仍以 `ui-function-information-architecture-plan.md` 为功能约束，但不在本轮优先进行视觉细化。

高保真阶段必须同步设计插图与页面，不允许先完成页面、最后再用占位图补插图。插图是信息层级和品牌识别的一部分，必须与页面组件、空态、AI 状态和内容密度一起评审。

## 2. 依据与不可违背的产品规则

| 依据 | 对高保真的约束 |
|---|---|
| `PRD.md` | 首页、搜索、商品详情、购物车、结算、订单、AI 导购构成 C 端主闭环 |
| `low-fidelity-prototype-functional-baseline.md` | 页面功能、状态门禁、入口串联已冻结；高保真不能重新发明业务流程 |
| `ui-function-information-architecture-plan.md` | 使用可信零售 + 智能辅助 + 低认知负担；品牌色、购买色、AI 色分离 |
| `backend-role-function-business-logic.md` | 购买、订单、支付、推荐同意和权限由后端状态决定 |
| `contracts/` | 引用、实时事实、SSE、支付和推荐的展示语义必须可追踪 |

必须保持的 C 端不变量：

1. 只有 `ON_SALE + ENABLED SKU + stock > 0` 才显示可执行购买主操作。
2. ES 只用于浏览和召回；价格、库存、订单和支付状态回 MySQL/实时接口确认。
3. 无推荐同意时只显示热门/规则推荐，不发送正式行为事件；撤回后立即停止新采集。
4. AI 回答、知识引用、实时事实、推荐候选和拒答必须是可区分的视觉区域。
5. AI 不直接下单、支付、改库存或改权限，只引导用户进入正常页面完成操作。
6. 失效购物车项、支付失败、SSE 断线和无证据拒答必须有就地解释与恢复动作。

## 3. 视觉方向与设计系统

### 3.1 视觉定位

采用 `ui-ux-pro-max` 检索得到的 Minimalism / Swiss Style 与既有 CLARITY Retail 方向：可信、克制、可读、适合商城购买和毕业设计答辩演示。避免玻璃拟态、紫色渐变、过度装饰卡片和大面积营销噪音。

### 3.2 C 端颜色职责

沿用 UI 方案的语义 token，不在页面中重新定义颜色：

| 语义 | Token | 用途 |
|---|---|---|
| 页面背景 | `--bg-page` | 商品浏览和内容承载 |
| 中性品牌 | `--brand` | Logo、导航、链接、返回、保存 |
| AI 状态 | `--ai` | AI 入口、检索中、引用、实时事实、推荐说明 |
| 购买行动 | `--action` | 加购、立即结算、提交订单、支付 |
| 成功 | `--success` | 有货、支付成功、已完成 |
| 警告 | `--warning` | 库存紧张、处理中、数据陈旧、降级 |
| 危险 | `--danger` | 缺货、失败、拒答、取消和高风险提示 |

颜色不能单独表达状态；状态标签必须同时有文字、图标或形状。高保真交付前要完成 WCAG 对比度实测并记录。

### 3.3 字体与布局基线

- 中文优先使用系统无衬线字体；英文/数字可使用与 `Rubik / Nunito Sans` 气质接近的字体组合，最终以 Figma 可用字体为准。
- 正文不小于 14px；移动端正文不小于 16px。
- 桌面最大内容宽度 1200–1280px；移动端支持 375px，另验 768px、1024px、1440px。
- 间距采用 4/8 基数；主要触控目标不小于 44×44px。
- C 端页面每屏只保留一个主 CTA；AI 操作和购买操作不使用同一视觉层级。

## 4. Figma 文件结构

建立一个 Design 文件，页面顺序固定如下：

```text
00_Cover
01_Foundations
02_Components
03_C01_Home
04_C03_Search
05_C04_Product_Detail
06_C05_Cart
07_C06_Checkout
08_C07_Payment
09_C09_Order_Detail
10_C11_AI_Assistant
11_C12_AI_Degraded
12_Illustrations
13_Prototype_Flows
14_Handoff
```

每个 C 端页面至少包含：

- Desktop 1440 × 1024 主画板
- Tablet 1024 × 900 适配画板
- Mobile 375 × 812 适配画板
- 正常态、关键异常态和空态
- 页面注释：`UI-FR-*`、`UI-TC-*`、数据来源、状态前置条件和关联插图 ID

## 5. C 端高保真页面清单

| 页面 | 高保真必须完成的区域 | 必须同步的插图/视觉资产 | 首要验收 |
|---|---|---|---|
| C01 首页 | 顶部导航、全局搜索、场景入口、分类、推荐、AI 入口、隐私同意门 | Hero 场景插图、分类图标/小插图、推荐空态 | 用户能区分搜索、推荐和问 AI |
| C03 搜索结果 | 搜索模式、建议、筛选、排序、商品卡、无结果、ES 降级 | 无结果插图、搜索降级插图或轻量状态图 | 条件可回显且能恢复 |
| C04 商品详情 | 画廊、价格、SKU、库存、CTA、参数、知识引用、评价、相关推荐 | 商品媒体规范、相关推荐空态、AI 侧栏状态插图 | 能理解“能不能买、为什么” |
| C05 购物车 | 商品行、价格变化、缺货/下架、登录合并、汇总栏 | 购物车空态、合并冲突提示图标/插图 | 失效项逐行恢复，不能误提交 |
| C06 结算 | 步骤条、地址、商品快照、金额、previewToken、错误总结 | 地址为空/失效插图，令牌过期状态图 | 服务端金额和状态可见 |
| C07 支付 | Intent/Attempt/Callback/Order 状态、处理中、成功、失败、过期 | 支付成功、失败、处理中插图 | 不重复支付，状态语义不混淆 |
| C09 订单详情 | 状态步骤、时间线、快照、支付记录、物流、售后 | 无物流、售后处理中状态图 | 按订单状态显示合法操作 |
| C11 AI 助手 | 会话、消息、流式状态、引用、实时事实、推荐候选、反馈 | AI 助手品牌插图、引用展开图标、推荐空态 | 回答/证据/事实/推荐可区分 |
| C12 AI 降级 | 无证据拒答、工具失败、SSE 重连、重试、转人工 | 无证据、服务降级、转人工插图 | 不编造事实，恢复路径明确 |

## 6. 同步插图设计原则（硬性）

### 6.1 插图不是装饰层

每张插图必须绑定一个用户任务或状态：发现商品、理解 AI、无结果恢复、购物车修复、支付结果、订单进度或转人工。禁止只为了“填充空白”生成无语义的装饰插图。

### 6.2 插图资产清单

第一轮高保真至少同步设计以下 12 类资产：

| 资产 ID | 使用位置 | 内容与构图要求 | 状态 |
|---|---|---|---|
| `ILL-HERO-01` | C01 首页 Hero | 抽象购物场景 + 搜索/AI 双入口；横向构图，右侧留文案空间 | 已完成：`mall-web/src/assets/illustrations/ill-hero-smart-shopping.svg` |
| `ILL-CATEGORY-01` | C01 分类入口 | 运动、数码、家居、服饰四组轻量图形；同一透视和描边 | 待设计 |
| `ILL-RECOMMEND-EMPTY-01` | 推荐同意前/无候选 | 表达“先选择是否允许个性化”，不制造焦虑 | 待设计 |
| `ILL-SEARCH-EMPTY-01` | C03 无结果 | 放大镜 + 可调整查询的方向提示；保留建议文字区域 | 已完成：`mall-web/src/assets/illustrations/ill-search-empty.svg` |
| `ILL-SEARCH-DEGRADED-01` | C03 ES 降级 | 表达“搜索服务暂时不可用”，附重试动作，不暗示商品消失 | 待设计 |
| `ILL-CART-EMPTY-01` | C05 空购物车 | 购物袋/商品轮廓 + 开始浏览 CTA | 已完成：`mall-web/src/assets/illustrations/ill-cart-empty.svg` |
| `ILL-CART-CONFLICT-01` | C05 合并冲突 | 两个购物袋合并的简洁图示，旁边显示处理选项 | 待设计 |
| `ILL-PAYMENT-RESULT-01` | C07 支付结果 | 成功/处理中/失败使用同一构图不同状态层，不重复画三套风格 | 已完成基准构图：`mall-web/src/assets/illustrations/ill-payment-result.svg` |
| `ILL-ORDER-EMPTY-01` | C09 无订单 | 订单轨迹/包裹线条图，附去浏览 CTA | 待设计 |
| `ILL-AI-MASCOT-01` | C11 AI 助手 | 非拟人化过度、可缩放的智能导购符号；不可代替状态文字 | 已完成：`mall-web/src/assets/illustrations/ill-ai-assistant.svg` |
| `ILL-AI-NO-EVIDENCE-01` | C12 无证据 | 文档/放大镜为空，明确“暂无商城依据” | 已完成：`mall-web/src/assets/illustrations/ill-ai-no-evidence.svg` |
| `ILL-AI-HANDOFF-01` | C12 转人工 | AI 对话气泡与客服耳机/人工节点衔接 | 待设计 |

### 6.3 插图技术与版权规则

- 优先 SVG，必要时使用 WebP/PNG；源文件统一纳入 Figma `12_Illustrations` 页面。
- 所有插图记录 `asset_id`、用途、尺寸、比例、明暗主题、作者/来源和许可证。
- 商品主图使用真实或明确授权的素材；没有素材时使用结构化占位，不伪造品牌商品图。
- ImageGen 生成的插图必须保留提示词、生成日期、变体编号和人工选定理由。
- 插图不得包含文字、价格、库存、订单号等动态事实；动态信息由真实 UI 文本渲染。
- 高保真稿中不允许出现“待补插图”的灰色占位框；如果资产未最终定稿，必须使用已评审的临时插图变体并标注 `TEMP-ASSET`。

## 7. Figma 组件与变量范围

### 7.1 第一批组件（C 端优先）

按依赖顺序建立：

1. `Button`：Primary/Secondary/Ghost/Danger，Default/Loading/Disabled。
2. `Input/SearchInput`：Default/Focus/Error/Disabled，含搜索建议浮层。
3. `StatusTag`：Sale/OutOfStock/Processing/Success/Error/Stale，文字 + 图形。
4. `ProductCard`：Grid/List、Available/LowStock/OutOfStock、推荐理由开关。
5. `ProductGallery`：主图、缩略图、无图和加载态。
6. `SkuSelector`：颜色/尺码、Selected/Disabled/Unavailable。
7. `ConsentGate`：Unknown/Denied/Granted、可撤回入口。
8. `EvidenceBlock`：引用、展开、来源版本/页码、无引用。
9. `RealtimeFactBlock`：实时查询、时间戳、降级。
10. `AiMessage`：User/Assistant/Streaming/Refusal/Error。
11. `CartLine`：Valid/PriceChanged/OutOfStock/OffSale。
12. `OrderTimeline`：Pending/Processing/Shipped/Completed/AfterSale。
13. `PaymentStatusPanel`：Intent/Attempt/Callback/Order 四层状态。
14. `EmptyState`：无结果、空购物车、无订单、无证据、服务不可用。

### 7.2 变量与样式

在组件之前创建并绑定：

- 颜色变量：页面背景、surface、文字、边框、brand、AI、action、success、warning、danger、focus。
- 间距变量：`spacing/xs` 至 `spacing/2xl`，遵循 4/8 节奏。
- 圆角变量：控件 6–8px，面板 10–12px，避免随意增大。
- 文本样式：Display、Heading、Body、Label、Caption、Price、Status。
- 效果样式：只保留少量层级明确的阴影；禁止每张卡片使用不同阴影。

## 8. 高保真页面与插图同步工作流

```text
阶段 0：Figma 连接与文件确认
  -> whoami / create_new_file 或确认目标 file key
  -> 只读检查页面、组件、变量、字体和团队库

阶段 1：设计系统基础
  -> 创建颜色/间距/圆角/文本/效果变量
  -> 建立 Button、Input、StatusTag、ProductCard 等基础组件
  -> 先通过截图和结构校验

阶段 2：插图资产包
  -> 为每个 C 端页面确定插图语义、比例、亮暗主题和 asset_id
  -> 设计插图变体并放入 12_Illustrations
  -> 由产品/导师确认插图是否表达正确任务

阶段 3：逐页高保真
  -> C01 首页 + Hero/分类/推荐插图
  -> C03 搜索 + 无结果/降级插图
  -> C04 详情 + 商品媒体/AI 侧栏
  -> C05/C06 交易异常 + 空态/冲突插图
  -> C07/C09 支付订单状态插图
  -> C11/C12 AI + 助手/无证据/转人工插图

阶段 4：原型连线与交互
  -> 连接正常、异常、恢复和返回路径
  -> 演示“能不能买、为什么不能买”和“AI 是否有依据”

阶段 5：QA 与交接
  -> 截图检查、响应式检查、WCAG 对比度、键盘焦点、文本溢出
  -> 输出 Figma 链接、页面清单、组件清单、asset manifest 和变更记录
```

每完成一个页面，必须同时完成该页面的关键插图状态；页面不允许以“插图后补”为完成条件。

## 9. Figma 到 Vue 3 的交接规则

1. Figma 组件名与 Vue 组件名保持一一对应，变体命名使用稳定的 `Property=Value` 形式。
2. Figma 变量映射到项目 CSS token；不得把导出的十六进制值散落在 Vue 页面。
3. 图片/插图以 `asset_id` 进入资源清单，代码只引用清单路径，不复制粘贴临时 URL。
4. 商品价格、库存、订单状态和支付状态仍由后端接口驱动；Figma 文案只展示状态语义。
5. Figma 原型中的禁用按钮、错误字段和空态必须在 Vue Test Utils/Playwright 中有对应验收。
6. 使用 Figma MCP 实施时，遵循 `get_design_context -> get_screenshot -> 资源下载 -> Vue 实现 -> 对比验证` 顺序。

## 10. 真实 Figma 执行状态

执行文件采用 Drafts 多文件分卷，完整链接与 file key 见 `figma-execution-state.md`。设计系统主文件：<https://www.figma.com/design/oRSF8gHvgc6iiWFlEVpbWF>

已确认：

- [x] Figma MCP 已连接，OAuth 登录成功，并暴露 `whoami/create_new_file/use_figma/get_metadata/get_screenshot`。
- [x] 已在 `1449005471's team` 的 Drafts 中创建 Design 文件，file key 为 `oRSF8gHvgc6iiWFlEVpbWF`。
- [x] 中文字体使用 `Noto Sans SC`，英文和数字使用 `Inter`，均已通过 Figma 可用字体检查。
- [x] 已建立 Starter 计划兼容的 3 Page + 15 Section 文件结构。
- [x] 已新增 4 个 Drafts 分卷，将商品发现、购物结算、订单与 AI、插图原型与交接分别控制在最多 3 个 Page。
- [x] 已建立 Light 模式颜色、间距、圆角变量，以及文本样式和效果样式。
- [x] 已完成 Cover 画板并通过截图检查。
- [x] 已写入 Foundations 画板，待额度恢复后执行截图检查。
- [ ] 商品主图和插图素材的来源/许可证已登记。
- [ ] `UI-FR-*`、`UI-TC-*`、`UX-WT-*` 走查问题已关闭或记录风险接受。
- [ ] Button、Input、StatusTag、ProductCard 等组件完成并通过结构/截图校验。
- [ ] 至少完成 C01、C04、C11 三页的视觉方向确认，再扩展其他页面。

当前状态：`FIGMA-BLOCKED-RATE-LIMITED`。Drafts 文件数量不构成当前限制；现已拆为 5 个 Drafts 文件，每个文件最多承载 3 个 Page。Starter 计划变量仅支持单模式，本轮只建立 Light，Dark 保留为后续扩展。设计系统主文件已有 Cover、Foundations、变量和样式；新增的 4 个分卷目前为空，后续 `use_figma` 写入被 Starter View 席位的 MCP 受限额度拒绝。准确续作点见 `figma-execution-state.md`。设计门禁继续保持未批准，直至核心画板、插图和 QA 完成。
