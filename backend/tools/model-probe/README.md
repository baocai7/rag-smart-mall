# Model Provider Probe

该工具按 Day 02/03 计划准备 100 次 OpenAI-compatible Chat/Embedding 探针，只保存指标，不保存模型正文、向量、Authorization header 或 API Key。

## 探针分布

- Chat 非流式 20 次；
- Chat 流式 30 次；
- Embedding 单条 20 次；
- Embedding 批量 20 次；
- 无效鉴权、非法请求和客户端超时 10 次。

错误探针不会故意打满供应商限流。429 通过正常 90 次请求被动观察，避免违反供应商使用规则或产生不必要费用。

## 配置

复用 `backend/deploy/.env` 中的模型变量，或复制本目录 `env.example` 到一个被 Git 忽略的本地 `.env`。工具不会输出变量值。

新加坡工作空间使用控制台显示的 **OpenAI 兼容地址**：
`https://<WorkspaceId>.ap-southeast-1.maas.aliyuncs.com/compatible-mode/v1`。
将其设置为 `MODEL_EMBEDDING_BASE_URL`，不要填入 DashScope 原生协议的 `/api/v1` 地址。
Key、工作空间域名和地域必须配套；`sk-ws` 是百炼新版 Key 格式，本身不代表 Key 无效。
参见[官方 Key 文档](https://help.aliyun.com/en/model-studio/get-api-key)和
[Embedding API 文档](https://help.aliyun.com/en/model-studio/text-embedding-synchronous-api)。

本地 Spring Boot 需从 `backend/` 或 `backend/smart-mall-app/` 目录使用 `dev` profile 启动，
才能通过 `application-dev.yml` 的相对路径导入 `deploy/.env`；修改 `.env` 后需要重启应用。
应用的 Chat/Embedding 配置现已修复 Spring record 构造绑定问题。旧构建即使能读到
`.env`，客户端仍可能拿到空值；请重新构建并重启后验证。独立 Node 探针不经过此绑定层。
探针的 `--env-file` 则独立于 Spring profile。Chat 变量缺失不影响独立 Embedding smoke。

知识库后台索引入口已实现，默认关闭。真实 provider 验收后设置
`KNOWLEDGE_INDEX_WORKER_ENABLED=true` 并重启应用，才会自动领取和消费上传文档。
该开关会产生实际模型调用；独立 smoke 通过不会自动启用它。
商品 Outbox 的对应开关是 `PRODUCT_OUTBOX_WORKER_ENABLED=true`，同样默认关闭，
开启后将自动消费已有商品事件并可能调用 Embedding；它不负责发布正式商品读 alias。
`text-embedding-v4` 每批最多 10 条，后台按该上限拆批；旧的 32 条配置也会被有效上限约束。
后台任务成功后仍需管理端显式发布版本，具体接口和并发门禁见
[知识索引与版本生命周期记录](../../../docs/05-评审与报告/今日完成报告-2026-10-19-后端-BE-KB-020与021-索引执行与版本生命周期.md)。

应用的 Chat/Embedding 请求另有 Redis 每 UTC 日调用上限，默认分别 200/1000 次，
由 `MODEL_DAILY_CHAT_CALLS` / `MODEL_DAILY_EMBEDDING_CALLS` 配置；每次 HTTP 重试也计数，
设为 0 停止该类调用。独立 Node 探针不经过应用门禁，仍须单独控制请求与费用。

先检查变量是否齐全：

```bash
cd /Users/ahs/Documents/毕设/backend
docker run --rm \
  --env-file deploy/.env \
  -v "$PWD:/work" \
  -w /work \
  node:22.20.0-alpine \
  node tools/model-probe/probe.mjs --check
```

## 使用 Docker 运行

仅确认 Embedding 时可使用独立 smoke，不依赖 Chat 配置，不保存响应正文、向量或 Key。
最多执行单条和四条批量两个请求，每次超时 10 秒；遇到额度错误即停止，不自动付费或重试：

```bash
cd /Users/ahs/Documents/毕设/backend
PATH=/Applications/Docker.app/Contents/Resources/bin:$PATH \
  /Applications/Docker.app/Contents/Resources/bin/docker run --rm \
  --env-file deploy/.env -v "$PWD:/work:ro" -w /work \
  node:22.20.0-alpine node tools/model-probe/embedding-smoke.mjs
```

退出码：0 表示两次协议/维度校验通过；1 表示 provider/协议/网络失败；2 表示缺少或非法配置。
`MODEL_QUOTA_EXHAUSTED` 包括百炼的 `AllocationQuota.FreeTierOnly`。需在供应商控制台确认
同区域 Key、免费额度及调用策略；不自动关闭“仅使用免费额度”，也不自动充值。
smoke 通过只能证明两次请求的联通与维度，不能替代以下完整 100 次探针和模型档案验收。

若输出 `TRANSPORT_ERROR` 且 `httpStatus` 为 `null`，表示尚未收到 HTTP 响应，不能据此判定
Key 无效、模型不可用或额度不足。先检查 DNS、TLS 和本机 VPN/代理路径；即使本地 HTTP
代理的 CONNECT 返回 200，后续 TLS 握手也可能失败。不要用关闭证书校验来绕过该问题。

不需要在电脑上安装新的 Node.js。首次执行会拉取固定 Node 镜像：

```bash
cd /Users/ahs/Documents/毕设/backend
docker run --rm \
  --env-file deploy/.env \
  -v "$PWD:/work" \
  -w /work \
  node:22.20.0-alpine \
  node tools/model-probe/probe.mjs
```

先做每类 1 次的最小联通验证：

```bash
docker run --rm \
  --env-file deploy/.env \
  -e PROBE_MODE=smoke \
  -v "$PWD:/work" \
  -w /work \
  node:22.20.0-alpine \
  node tools/model-probe/probe.mjs
```

结果写入 `tools/model-probe/results/`，该目录由 Git 忽略。完整探针预计产生 100 次请求和对应供应商费用，必须先完成 Key、区域、余额告警和预算确认。

## 输出

- `probe-<run-id>.jsonl`：每次请求的类型、HTTP 状态、延迟、首数据块、维度、token、trace/限流头和错误类别。
- `summary-<run-id>.json`：成功率、p50/p95、状态分布、返回维度、token 合计和可选费用估算。

`timeToFirstDataMs` 是客户端收到第一个非空流数据块的时间，不等同于供应商内部首 token 指标；论文中必须使用本工具定义的口径。
