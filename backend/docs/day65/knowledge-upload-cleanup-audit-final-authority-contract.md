# B07 知识清理完成审计后的当前授权

2026-11-01，延续上传最终登记的审计后复核。清理完成原先在文件 DELETED、意图 COMPLETED 写入后、审计前复核权限；`KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED` 审计写入期间若另一事务提交撤权，原流程仍可能成功提交。领取/删除许可、列表详情、defer 释放与存储事务外边界保持既有口径，本项只收紧完成审计之后的授权窗口。

## 行为

保留 claim/validate/reserveDelete 既有授权与审计前复核，在真实完成审计写入后再复核同一 actor 当前权限。权限撤销或身份改变抛 403，最终授权依赖错误抛脱敏 503；异常退出原完成事务，文件 DELETED、意图 COMPLETED 与新完成审计一起回滚。物理 DELETE 仍在 SQL 事务外，已删除对象不能随回滚恢复；意图回到 PENDING，后续确认缺失可补完成，不再发第二次 DELETE。内部 defer 释放只匹配当前 token，不授予新删除权，不伪造当前角色。

成功角色范围、fingerprint/confirmation、静默期、预算 3、自然重放、no-store 与完成审计字段保持。恢复权限后仍可对同一失败文件明确 cleanup。新复核只缩小完成审计期间的授权窗口，不新增审计或改变操作结果。

完成仍为原 REQUIRES_NEW/READ_COMMITTED/五秒事务。最终复核之后到 commit/响应仍有窗口，不宣称撤权与提交全程永久互斥；领取/删除许可审计后窗口、列表详情读后授权、外部任意修改历史权限也不在本项范围。对象存储 HEAD/DELETE 仍在实际 SQL 事务外。

## 验证设计

新增三项参数化执行：完成审计后撤权、改变身份或使最终授权数据库读取失败。检查异常分类/脱敏与完成审计调用已执行；单元本身不证明数据库回滚。原完成单测补审计后 mock 撤权/503。

在既有 OwnedKnowledgeUploadCleanupHttpScenario 增真实 HTTP 观察。仓储 spy 委托真实 SQL 写 `KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED`，在当前事务内先确认完成审计行已增加，再由另线程独立连接提交合成权限撤销。请求应 403，文件保持 FAILED、完成回执 0、意图 PENDING，对象因事务外 DELETE 已缺失；恢复权限后确认缺失 200，无第二次 DELETE。保留旧完成审计拒写、HEAD 后撤权。

只有新合成容器/账户/TXT，真实 JWT、SQL、MinIO、事务、回滚；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争，不证明正式资料质量、容量、多实例或整个系统 Gate。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1704/228 类通过，24.582 秒/15:39:17，零失败/错误/跳过；新增五 unit（新一类三参数化 + 原完成类两例）。`KnowledgeUploadRegistrationHttpIT` 首轮 1/1 通过 20.62 秒/15:39:51。清理旅程 67 次 HTTP=前阶段 64+本项 3（指纹 GET+审计后撤权+确认缺失），登记 41 不变。完成审计已写入后独立撤权 403，FAILED/PENDING/完成回执 0，对象已物理删除；恢复后确认缺失 200 且无第二次 DELETE。终态 11 完成意图/11 完成审计/11 DELETED，4 已登记文件/对象保留，HEAD34/DELETE11/实际委托删除 8，模型 0。

5 自有 Java（1 生产修改、1 新 unit、3 旧测试扩展）、当前 30 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全配置/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `7802a21c0f14ee4364d025c65004ad997d18a081d237de16cb40e7989cc36e83`，证据 `evidence/knowledge-upload-cleanup-audit-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/commit 响应窗口和完成 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对清理领取或删除许可审计后授权或其它独立授权窗口，不触待批 Embedding，继续后端开发。
