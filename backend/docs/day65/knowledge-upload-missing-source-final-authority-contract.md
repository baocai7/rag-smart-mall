# 知识上传缺失来源查找当前授权

2026-11-02，延续知识动作回执缺失查找口径。POST `/api/v1/admin/knowledge/sources/{sourceId}/versions` 原先先查当前 `knowledge:manage`，缺失 `findSource` 直接 404。本项在查找后复核同 actor 当前 DB 权限：空结果撤权 403 非 404；预检事务改为 READ_COMMITTED，使已提交撤权对同连接复核可见。解析仍在授权前。不触待批 Embedding。本项不改暂存/登记写成功路径语义。

## 行为

既有 POST 保留知识文件受理且不是删除/发布授权。sourceId 先规范化：非法 id 400，且不访问仓储/授权。预检/暂存/登记保持 REQUIRES_NEW：当前 DB `knowledge:manage` 通过后执行真实 `findSource`，缺失时再复核同一 actor。空结果在撤权时 403 非 404。仍授权的缺失来源 404。查找依赖错误 503 脱敏。JWT 角色不符仍 403。预检隔离改为 READ_COMMITTED/5 秒，避免 REPEATABLE_READ 快照挡住已提交撤权。

新复核只缩小查找后窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：缺失预检后撤权 403 非 404；仍授权的缺失预检 404；保留原 404 文案；缺失暂存后撤权 403 非 404；缺失登记后撤权 403 非 404；缺失后授权查询失败 503；仍授权的预检不触存储。检查异常分类。单元本身不证明数据库隔离。既有暂存/登记项保持。

新增真实 HTTP IT。仓储 spy 委托真实 `findSource`，由另线程独立连接提交合成 `knowledge:manage` 撤销。请求应 403 非 404；恢复权限后缺失来源 404。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 sourceId 400。首轮因预检默认隔离不可见已提交撤权得到 404，改为 READ_COMMITTED 后次轮通过。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2203/232 类通过，59.987 秒/01:01:54，零失败/错误/跳过；新增七 unit。`KnowledgeUploadMissingSourceAuthorityHttpIT` 次轮 1/1 通过 20.87 秒/01:00:48。新行程 11 次 HTTP=2 登录+9 应用。缺失查找后独立撤权 403；恢复后 POST 404，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 sourceId 400 保持。终态 sourceId 997441100、authorizedMissing NOT_FOUND，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `68f67f7bb00cba85a7f732bd89402e472007aa1ca2d5506731d61c1e70e10f42`，证据 `evidence/knowledge-upload-missing-source-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
