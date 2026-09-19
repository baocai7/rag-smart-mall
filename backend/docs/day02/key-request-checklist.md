# 测试 API Key 申请与保管清单

## 创建前

- [ ] 确认供应商和账号：首测建议阿里云百炼。
- [ ] 确认区域：首测建议华北 2（北京），不跨区域混用 Base URL 和 Key。
- [ ] 确认账号实名认证要求和费用承担人。
- [ ] 设置余额提醒、调用告警和 100 元/月硬上限。
- [ ] 确认只用于开发探针，不授予控制台管理、云资源管理等无关权限。

## 创建时

- [ ] Key 命名包含项目和用途，例如 `rag-smart-mall-probe`。
- [ ] 不把 Key 粘贴到聊天、Issue、截图、文档或 IDE 运行配置共享文件。
- [ ] 只写入 `backend/deploy/.env` 中 `MODEL_CHAT_API_KEY` 与 `MODEL_EMBEDDING_API_KEY`。
- [ ] 同一 Key 用于两个接口时仍通过两个环境变量注入，便于后续拆分和轮换。
- [ ] 记录创建日期、账号主体、区域和销毁日期，不记录 Key 明文。

## 创建后

- [ ] 执行 `git check-ignore -v backend/deploy/.env`。
- [ ] 运行探针前只输出变量 `SET/UNSET`，不得打印值。
- [ ] 先运行 1 次最小探针，确认模型名、余额和 Base URL，再执行 100 次。
- [ ] 发现 401/403 时停止，不在日志中输出 Authorization header。
- [ ] 发现异常费用或 429 时停止，不自动付费扩容。
- [ ] Day 03 完成后轮换或删除临时 Key。

## 推荐本地变量

```text
MODEL_CHAT_BASE_URL=
MODEL_CHAT_API_KEY=
MODEL_CHAT_NAME=
MODEL_EMBEDDING_BASE_URL=
MODEL_EMBEDDING_API_KEY=
MODEL_EMBEDDING_NAME=
MODEL_EMBEDDING_DIMENSIONS=1024
```

真实值不得进入 `env.example` 或 Git 历史。
