# admin-web · 智购商城管理端（B 端）

独立于消费者端（`mall-web`）的后台管理前端工程。架构来源为自研仓库 `code-generator-tool` 的 `vue3-frontend-framework` 分支，已完整重写为 TypeScript，技术栈与 `mall-web` 对齐。

> **配套文档**
> - 操作手册（启动、新增页面、权限菜单、请求层、组件用法、排障）：`docs/05-评审与报告/管理端操作指南.md`
> - 架构决策、移植清单、与既有文档的冲突处理：`docs/03-架构与技术方案/管理端前端架构与技术选型-最新基线.md`

## 技术栈

Vue 3.5 + TypeScript 6 + Vite 8 + Vue Router 4 + Pinia 4 + Element Plus 2.14 + SCSS

按需导入由 `unplugin-auto-import` / `unplugin-vue-components` 完成：Element Plus 组件与 `ElMessage` 等 API 无需手动 import。

## 快速开始

```bash
npm install
npm run dev          # http://127.0.0.1:5174/
```

| 命令 | 作用 |
|---|---|
| `npm run dev` | 开发服务器（端口 5174，避开 C 端的 5173） |
| `npm run build` | 类型检查 + 生产构建 |
| `npm run type-check` | 仅类型检查，不产出 |
| `npm run preview` | 预览构建产物 |

环境变量见 `.env.example`。`staging` / `production` 模式下若 `VITE_ENABLE_MOCK=true`，构建会主动失败。

## 目录结构

```
src/
├── api/            axios 封装与接口定义（拦截器返回 response.data，apiClient.post<T>() 直接得到 T）
├── components/
│   ├── Layout/     应用外壳：MainLayout / Sidebar / Navbar / TagsView / Breadcrumb / Footer
│   ├── IconSelector/  Iconify 图标选择器
│   ├── ImagePicker/   图库选择器（单图 / 多图）
│   ├── RichEditor/    wangEditor 封装
│   ├── Login/         登录页插画
│   ├── Settings/      主题设置面板
│   └── Watermark/     全局水印
├── data/           Iconify 图标分类数据
├── directives/     v-lazyLoad
├── plugins/        registerElementPlus(app)
├── router/         路由表 + 登录态守卫
├── stores/         user / permission / settings / tagsView
├── styles/         global.scss
├── types/          共享类型（menu.ts 等）
├── utils/          errorHandler、缓存、校验、时间、性能等
└── views/          页面（含 demo/ 演示页，可按需删除）
```

## 需要注意的地方

- **`auto-imports.d.ts` 与 `components.d.ts` 必须提交**。它们由 Vite 插件生成，`vue-tsc` 依赖它们识别 `<el-xxx>` 组件。首次拉取代码后先跑一次 `npm run dev` 或 `npx vite build` 生成。
- **菜单由前端配置 + 角色过滤**：菜单树在 `src/config/admin-menu.ts`，由 `/auth/me` 返回的角色过滤后写入 permission store，后端**不需要下发菜单**。调用点已接入登录、守卫恢复与登出。菜单为空时自动回落 `Sidebar.vue` / `Navbar.vue` 内置的 `defaultMenus`。
- **后端契约收敛在两处**：`src/api/endpoints.ts`（路径）与 `src/api/envelope.ts`（响应信封）。后端接口就绪后通常只改这两个文件；把 `VITE_ENABLE_MOCK` 设为 `false` 即切换到真实登录。
- **履约 B09/B10/B11 已接真实 API**：`/fulfillment/queue`、`/fulfillment/shipping`（`admin-fulfillment.ts`）、`/fulfillment/inventory`（`admin-inventory.ts`，Day28）。C 端支付后可在队列领取并发货；库存页可查余额/流水并做现存调整。
- **商品索引 B05 已接真实 API**：`/index-sync` → `GET/POST /admin/catalog/index-jobs`（需 `index-job:manage`；重试仅登记 RETRY_WAIT）。
- **知识库 B06/B07/B08 已接真实 API**：`/knowledge/sources`（创建/元数据/绑商品/启停）、`/knowledge/versions`（上传 + Day39B 分块预览）、`/knowledge/jobs`（列表/详情/重试）。版本发布回滚、worker/Embedding/ES 未宣称完成，页面不伪造这些能力。
- **治理与客服设计骨架**：B12 异常订单、B13 退货入库、B14 咨询队列、B16 FAQ 管理、B21 系统参数、B22 模型档案、B23 MCP 工具、B24 健康与任务、B25 审计日志均已按原型完整建立诚实设计骨架页（禁用未开放操作、不伪造假数据，B24 优先探测 Actuator 健康）。
- **`src/types/auth.ts` 需与 `mall-web` 同步**：两端共用同一后端，角色码与用户结构必须一致。
- **视觉尚未对齐 UI 基线**：当前沿用来源仓库的旧视觉。管理端页面应以 `mall-ui-prototype/admin/*.html`（27 页原型）为准重做。
- 新增样式请勿在模板里写 `e.target.value` 这类隐式 `any` 访问，`tsconfig` 已开启 `noUnusedLocals` / `noUnusedParameters`，未使用的 import 会导致构建失败。
