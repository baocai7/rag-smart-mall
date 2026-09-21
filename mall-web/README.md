# 智购 mall-web（C 端）

Vue 3 实现载体。**长什么样以 `mall-ui-prototype/` 为准**，本目录负责路由、壳、HTTP/SSE 和后续按原型填页。

当前主路径已经按原型填完业务页：A01 登录、A02 注册、C01 首页、C02 分类、C03 搜索、C04 详情、C05 购物车、C06 结算、C07 支付结果、C08 我的订单、C09 订单详情、C10 申请售后、C11 AI 导购、C12 商品 AI 抽屉、C13 个人中心、C14 收货地址、C15 AI 会话记录、C16 账号与隐私（P2 占位）。

## 技术栈

Vue 3.5 + Vite 8 + TypeScript + Vue Router 4 + Pinia 4 + Axios + Fetch POST SSE。开发期可用 MSW 2 替身 `/api/v1`。

## 现在能看到什么

- 44px Apple 顶栏：商店 / 影音 / 办公 / 智能家居 / 穿戴 / AI 导购 / 订单
- 首页按原型：分类轨、上新、精选推荐（仅 POPULAR/NEW/SCENE/SESSION）
- 分类 / 搜索 / 详情 / 购物车 / 结算走领域 API（开发期 MSW）；筛选条件在 URL
- 结算金额来自服务端预览；提交订单后不自动模拟支付，进入支付结果页再显式 mock-pay
- 支付结果区分待支付 / 失败 / 成功 / 重复支付 / 已取消
- 我的订单走账户侧栏；订单详情按原型全宽展示进度、物流与金额快照
- 申请售后走领域 API（开发期 MSW），提交后订单进入售后中
- AI 导购按原型：商品问答走 SSE，智能导购走商品检索；拒答与订单查询可演示
- 商品详情「问 AI」打开右侧抽屉，携带当前商品上下文；会话记录保存在本机
- 账号与隐私按原型展示开关与说明；导出/改密/注销明确为规划中，不假装已提交后端任务
- 登录 / 注册走领域 API（开发期 MSW），access token 只留内存
- 结算页顶栏按原型收成 Logo + 返回购物车 + 问候，不展示全站导航与页脚
- 支付结果页顶栏按原型收成 Logo + 我的订单，保留页脚版权条
- 未知路由走商店壳上的原型空态，提供回首页和问 AI
- 申请售后页顶栏按原型收成 Logo + 返回订单详情，保留页脚
- 商品评价与订单空态按原型使用圆形图标，评价仍标为规划中
- 个人中心分区标题按原型带 ORDERS / SERVICES / GUIDE CONTEXT / DELIVERY 英文小标签
- 购物车按原型展示 7 天无理由退换、优惠券「暂无可用」和满 ¥99 包邮提示；成交金额仍以下单页为准
- 个人中心 / 收货地址需登录；优惠券、积分、收藏仍标为规划中

## 启动

操作细节见仓库文档 `docs/05-评审与报告/前端操作指南.md`。

```bash
cd mall-web
npm install
npm run dev
```

浏览器打开终端给出的地址（默认 `http://127.0.0.1:5173/`，端口占用时会递增）。

开发默认 `VITE_ENABLE_MOCK=true`。后端目前只放行 Actuator，没有 C 端业务 Controller，不要为了「联调」关掉 Mock 后指望商品接口可用。

接到正在运行的后端：

```bash
npm run check:backend
```

需要 Docker Desktop + `backend` 的 Compose + `smart-mall-app`（profile `dev`）监听 `8080`。2026-09-20 本机已实测该健康检查为 `UP`，Vite 代理 `/actuator/health` 同步返回 `UP`。详情见仓库 `docs/05-评审与报告/前端操作指南.md`。

## 质量门禁

```bash
npm run check
```

含 mock 扫描、环境检查、OpenAPI 生成入口、类型、lint、单元/组件测试、生产构建。

## 下一步

按 `mall-ui-prototype` 对照打磨剩余视觉/交互细节；OpenAPI 冻结后关 MSW、接真实 `/api/v1`。B 端不在本工程演进，见 `admin-web/`。
