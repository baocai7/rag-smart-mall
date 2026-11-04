# 顾客资料更新写后当前授权

2026-11-02，延续资料读口径。PATCH `/api/v1/users/me` 原先仅 JWT `CUSTOMER` 与 `requireActive`，更新后不再核当前 DB 顾客身份。本项改为独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务，并以同 actor 当前 DB `CUSTOMER` 复核：写后撤权 403 且昵称回滚。昵称先规范化，非法字段 400 不访问仓储。空资料或版本冲突后再核，撤权 403 非 404/409。资料读保持既有复核。不触待批 Embedding。本项不改购物车路径语义。

## 行为

既有 PATCH 保留本人资料更新且不是删除授权。actor 与命令 userId 必须一致。写入保持独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务：当前 DB 顾客资格通过后，真实 `updateNickname` 再复核同一 actor。撤权或身份改变 403 且同事务回滚，不返回改后快照。依赖错误 503。JWT 角色不符仍 403。匿名 401。响应 `Cache-Control: no-store`。

新复核只缩小资料更新写窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增十项：缺失主体在写入前拒绝；伪造顾客角色在写入前拒绝；actor 不符在写入前拒绝；仍授权更新成功；写后撤权 403；写后身份改变 403；空资料后撤权 403 非 404；仍授权缺失资料 404；版本冲突后撤权 403 非 409；授权库失败 503。检查异常分类。单元本身不证明数据库隔离。既有 UserProfileIT 与资料读保持。

新增真实 HTTP IT。仓储 spy 在 `updateNickname` 后由另线程独立连接提交合成 actor CUSTOMER 角色撤销。请求应 403 且昵称回滚；恢复权限后更新 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法请求体 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2542/263 类通过，32.271 秒/14:16:34，零失败/错误/跳过；新增十 unit。`UserProfileUpdateAuthorityHttpIT` 首轮 1/1 通过 29.67 秒/14:15:52。新行程 11 次 HTTP=2 登录+9 应用。写后独立撤权 403 且昵称回滚；恢复后更新 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法请求体 400 保持。终态 userId 997911、nickname Updated profile、writeAfterRevocation true，模型调用 0。

5 自有 Java（2 生产修改、3 测试）、当前 30 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `9cc64126ec27100337c302ea0cd5c778b841f170198669ba216bf119b47b0ea1`，证据 `evidence/user-profile-update-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；购物车与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
