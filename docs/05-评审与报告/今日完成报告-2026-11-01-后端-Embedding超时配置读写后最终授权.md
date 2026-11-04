# Embedding超时配置读写后最终授权

Embedding 超时配置管理原先只在开始查当前 `config:manage`，读完 ACTIVE/历史或写完审计后不再复核。Chat 超时同类窗口已收紧。本项把 `read`/`publish` 收成与 Chat 超时同一口径：真实 SQL 后再核同 actor 当前资格，撤权 403，写后整单回滚；ACTIVE 中途变化 409。不应用仍待批准的 Embedding 客户端超时补丁，也不新增 Security 精确匹配。

事务最终复核至返回的窗口未消除；不能宣称永久撤权互斥。设计与限制见[专项契约](../../backend/docs/day65/embedding-timeout-settings-final-authority-contract.md)。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1797/228 类通过，31.498 秒/17:06:01，零失败/错误/跳过；新增八 unit。`EmbeddingTimeoutSettingsAuthorityIT` 首轮 1/1 通过 15.14 秒/17:15:15。新行程 8 次服务观察=4 成功+2 撤权屏障+2 读/写后 403。

新增观察在真实 history/audit 写入后，另线程提交 `config:manage` 撤权，读 403 不返回 snapshot，写 403 且版本/审计回滚。恢复后读/发布成功，终态 2 版本/2 审计。模型 HTTP 0。客户端补丁未应用，安全匹配未新增，因此管理 HTTP 仍 denyAll，本项不以 HTTP 验收该路径。

3 自有 Java（1 生产修改、2 测试）；当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22、三 POM、安全配置/原 Embedding 客户端保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `0ece443f40273aff57d67d4f1ee93e123951ca8a5ba2ee7de1e7733af48b5686`，证据 `evidence/embedding-timeout-settings-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立当前授权窗口或 B21 管理 UI 后端接线，继续后端开发。

## 证据边界

新 unit 只证明读后/写后异常分类；IT 使用真实 MySQL/Redis 和业务 SQL，spy 仅委托真实 history/audit 后加入独立撤权屏障。合成账户、worker 停用、无正式模型，不能当作客户端超时、HTTP 路由、索引/语义质量或多实例验收。归档仅 case/status、数值/用例及哈希，不包含 token、cookie、秘密或文档原文。
