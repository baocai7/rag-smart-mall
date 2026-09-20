# 智购 mall-web（C 端）

Vue 3 实现载体。**长什么样以 `mall-ui-prototype/` 为准**，本目录负责路由、壳、HTTP/SSE 和后续按原型填页。

当前主路径是 C 端**框架**，不是旧 Clarity 商品页，也不是把 44 页 HTML 逐页抄进 Vue。

## 技术栈

Vue 3.5 + Vite 8 + TypeScript + Vue Router 4 + Pinia 4 + Axios + Fetch POST SSE。开发期可用 MSW 2 替身 `/api/v1`。

## 现在能看到什么

- 44px Apple 顶栏：商店 / 影音 / 办公 / 智能家居 / 穿戴 / AI 导购 / 订单
- 登录灰底居中卡、账户侧栏壳
- 中间是 `FrameworkCanvas`（pageId + 对应原型文件），业务页尚未实现
- 画布会显示 MSW 开关，以及是否探测到 `smart-mall-app` 的 `/actuator/health`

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

按 `mall-ui-prototype` 填 C01 起的业务页；OpenAPI 冻结后关 MSW、接真实 `/api/v1`。B 端不在本工程演进，见 `admin-web/`。
