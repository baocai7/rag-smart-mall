# B21 Embedding超时配置读后/写后当前授权

2026-11-01，Chat 超时管理 read/publish 已在 ACTIVE/历史与审计写后再核同 actor；Embedding 超时配置服务原先只在开始 `mayManage`。本项把管理 read/publish 收成与 Chat 超时同一口径。不应用仍待批准的 Embedding 客户端超时补丁，不新增 Security 精确匹配，因此管理 HTTP 路由仍保持 denyAll，本项不以 HTTP 验收该路径。

## 行为

`read` 改为短 READ_COMMITTED/5 秒：当前 DB ACTIVE 未删用户 + ACTIVE PLATFORM_ADMIN + `config:manage` 通过后读 ACTIVE 与历史，再读同 key ACTIVE 并复核同 actor。ACTIVE 文档改变 409，不返回混合 history；撤权 403 优先于版本冲突，不返回 snapshot。依赖故障 503。`publish` 在退役旧 ACTIVE、插入新版本与审计写完后再复核同 actor；另一连接已提交撤权则 403，旧退役/新版本/审计回滚。`current()` 运行时 REQUIRES_NEW 读取、部署默认与客户端 HttpRequest.timeout 不改。

成功角色判定、严格 JSON、版本 CAS、有限历史保持。新复核只缩小读后/写后窗口。最终复核到返回仍有窗口，不宣称永久原子撤权。不新增路由/DDL/字段，不改 SecurityConfiguration。

## 验证设计

新增八项 unit：读后撤权/末次 DB 故障/actor 变化/ACTIVE 变化，写审计后撤权/末次 DB 故障/actor 变化及正序。不把 unit 当作数据库回滚证明。

新增服务层 IT：仓储 spy 委托真实 `history`/`audit` SQL，在当前 RC 事务内完成后由另线程独立连接提交 `config:manage` 撤销。读应 403 且不留下 snapshot；写应 403 且版本/审计回滚。恢复后读/发布成功。不启动管理 HTTP、不改安全匹配、不改 Embedding 客户端。

只有新合成容器/账户/`sys_config` 夹具，真实 SQL、Redis、事务；无真实 provider/业务库、DDL、新路由。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1797/228 类通过，31.498 秒/17:06:01，零失败/错误/跳过；新增八 unit。`EmbeddingTimeoutSettingsAuthorityIT` 首轮 1/1 通过 15.14 秒/17:15:15。新行程 8 次服务观察=4 成功+2 撤权屏障+2 读/写后 403。读后独立撤权 403，写后独立撤权回滚至 1 版本/1 审计，恢复后发布至 2/2。终态模型 0，客户端补丁未应用，安全匹配未新增。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 客户端保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `0ece443f40273aff57d67d4f1ee93e123951ca8a5ba2ee7de1e7733af48b5686`，证据 `evidence/embedding-timeout-settings-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和 REQUIRED 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding 客户端/安全匹配，继续后端开发。
