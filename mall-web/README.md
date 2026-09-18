# 智购 mall-web

基于 UI 设计说明书与前端任务拆分的 Vue 3 前台 / 后台工程。

## 视觉体系

当前采用 **CLARITY**（见仓库根目录 `rag_smart_mall_ui_redesign_v2.md`）：
暖石灰底 × 海石蓝 Brand × 琥珀 Action × AI 青绿。

## 已完成阶段

| 阶段 | 内容 |
| --- | --- |
| 第一部分 | 工程、Token、Portal/Auth 壳、A01/A02/C01 |
| 第二部分 | AdminShell、B00/B01、C02/C03/C04、RBAC |
| 第三部分 | C05–C09 交易闭环、C13/C14 账户与地址 |
| 视觉重构 | CLARITY Token / 三壳 / 按钮语义 / 前台页收口 |
| 第四部分 | FE-AI：C11/C12 Mock SSE、状态机、引用 / 拒答 / MCP 结果卡 |
| 第五部分 | 后台商品域：B02 分类品牌、B03 商品列表、B05 索引同步 |
| 第六部分 | B04 商品编辑（基础 / SKU / 媒体 / 知识入口） |
| 第七部分 | B06 知识列表、B07 上传与解析任务（异步进度 / 重试 / 分块预览） |
| 第八部分 | B09 待履约队列、B10 发货录入、B11 库存盘点 |
| 第九部分 | B14 咨询队列、B16 FAQ 管理 |
| 第十部分 | B20 用户权限、B21 系统参数、B24 健康与任务、B25 审计日志 |

## 第五 — 十部分演示

```text
后台登录（admin / admin123）
→ 用户权限：禁用 ops_temp、重置凭证、改角色（最后 ADMIN 保护）
→ 系统参数：改阈值 / 开关；密钥仅覆盖不回显
→ 健康与任务：组件灯 + 失败重试；清缓存输入「清理平台缓存」
→ 审计：按 actor / action / traceId 筛选看 before/after
客服：cs / cs123 → 咨询队列 / FAQ
```

数据另含 `zg_admin_support_v1`、`zg_admin_platform_v1`。

## 启动

```bash
cd mall-web
npm install
npm run dev
```

- 前台：http://127.0.0.1:5173/
- 后台：http://127.0.0.1:5173/admin/login
- AI：http://127.0.0.1:5173/assistant

## 下一步

P1：B15 接管台、B18 报表、B22/B23 模型与 MCP；或联调真实后端 API。
