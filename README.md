# RAG Smart Mall

基于 Spring Boot、Spring AI 与 Elasticsearch 规划的 RAG 智能购物商城毕业设计项目。仓库同时保存需求基线、软件工程文档、UI 原型、前端实现和后端工程。

## 当前状态

- 后端 Day 01 工程底座已完成：Java 21、Spring Boot 3.4.5、Maven 多模块、四环境配置、默认拒绝安全策略、统一错误协议、Trace ID 与架构测试。
- 本地运行时基础设施已完成：项目专用 Docker MySQL 8.0.36、Redis 7.2.14、Elasticsearch/Kibana 8.15.3 和 MinIO 私有桶；Flyway V1-V3 已通过空库验收。
- 前端实现位于 `mall-web/`；页面与视觉的唯一基线是 `mall-ui-prototype/`。C 端框架已落地，开发期经 Vite 代理探测后端 `/actuator/health`；业务 `/api/v1` 仍用 MSW。
- JWT/RBAC、商品、购物车、订单、库存、RAG、MCP 工具等业务接口尚未实现，不应将当前工程视为可用商城成品。

## 仓库结构

```text
rag-smart-mall/
├── backend/                       Spring Boot 后端与只读 MCP 服务
├── mall-web/                      Vue 3 前端工程
├── mall-ui-prototype/             44 页高保真 UI 原型（视觉唯一基线）
├── docs/                          需求、架构、计划、评审、图集与数据库脚本
├── prd-handoff-智能购物商城-v1/    可追溯需求交接包
└── 项目文档索引.md                 文档导航与基线说明
```

## 快速验证后端

环境要求：Java 21、Maven 3.9+、Docker Desktop。

```bash
cd backend
cp deploy/env.example deploy/.env
# 填写本地凭据后启动项目专用中间件
docker compose --env-file deploy/.env -f deploy/docker-compose.yml up -d

mvn clean verify
mvn -pl smart-mall-app spring-boot:run -Dspring-boot.run.profiles=dev
```

主应用默认端口为 `8080`，只读 MCP 服务默认端口为 `8081`。工程不会隐式选择环境，启动时必须明确指定 profile。

## 快速启动前端

环境要求：以 `mall-web/package.json` 中声明的 Node.js 与包管理器约束为准。

```bash
cd mall-web
npm install
npm run dev
```

操作细节见 [前端操作指南](./docs/05-评审与报告/前端操作指南.md)。后端须先按该文档或 [后端启动指南](./docs/05-评审与报告/后端项目启动与停止操作指南.md) 拉起 Compose 与 `smart-mall-app`。首页画布应显示「已连接到 smart-mall-app（8080）」；商品等业务接口尚未开放。

## 重要文档

- [项目文档索引](./项目文档索引.md)
- [后端 Day 01 执行报告](./docs/05-评审与报告/后端工程搭建Day01执行报告.md)
- [项目搭建日志（2026-09-17 至 2026-09-18）](./docs/05-评审与报告/项目搭建日志-2026-09-17至2026-09-18.md)
- [今日完成报告（2026-09-18）](./docs/05-评审与报告/今日完成报告-2026-09-18.md)
- [Docker 操作指南](./docs/05-评审与报告/Docker操作指南.md)
- [数据库评审报告](./docs/05-评审与报告/数据库评审报告.md)
- [前端架构最终基线](./docs/03-架构与技术方案/前端架构与技术选型-最终基线.md)
- [前端操作指南](./docs/05-评审与报告/前端操作指南.md)
- [今日完成报告（2026-09-20）](./docs/05-评审与报告/今日完成报告-2026-09-20.md)
- [后端项目启动与停止操作指南](./docs/05-评审与报告/后端项目启动与停止操作指南.md)

## 配置与安全

- 真实 `.env`、本地 profile、证书、密钥、IDE 配置、依赖和构建产物均由根目录 `.gitignore` 排除。
- 可提交的环境变量模板位于 `backend/deploy/env.example` 和 `mall-web/.env.example`，模板不得填写真实凭据。
- 首次接入基础设施前，应复制模板到本地环境文件，并通过安全渠道注入密钥。
