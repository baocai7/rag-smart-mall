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
