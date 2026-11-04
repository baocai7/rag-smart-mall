# 顾客结账预览当前授权

2026-11-02，延续购物车删行写口径。POST `/api/v1/checkout-previews` 原先仅 JWT `CUSTOMER` 且 `order:create`，查找地址与购物车后不再核当前 DB 下单权限。本项改为独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务，并以同 actor 当前 DB `CUSTOMER` + `order:create` 复核：读后撤权 403 且不写入预览。空地址后再核，撤权 403 非 404。下单创建保持既有 `lockActiveUser`。不触待批 Embedding。本项不改订单创建/读/取消路径语义。

## 行为

既有 POST 保留本人结账预览且不是删除授权。actor 与命令 userId 必须一致。独立短事务在真实地址查找与 `findActiveCart` 后，再核同一 actor 当前 DB 活跃用户 + 活跃 `CUSTOMER` + `order:create`。撤权或身份改变 403 且不保存预览。依赖错误 503。JWT 角色或权限不符仍 403。匿名 401。响应 `Cache-Control: no-store`。

新复核只缩小结账预览窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增十项：缺失主体在查找前拒绝；伪造下单授权在查找前拒绝；actor 不符在查找前拒绝；仍授权预览成功；读后撤权 403；读后身份改变 403；空地址后撤权 403 非 404；仍授权缺失地址 404；空车后撤权 403 非冲突；授权库失败 503。检查异常分类。单元本身不证明数据库隔离。既有 CheckoutPreviewIT 与购物车路径保持。

新增真实 HTTP IT。仓储 spy 在 `findActiveCart` 后由另线程独立连接提交合成 actor CUSTOMER 角色撤销（删除该用户 `sys_user_role`，不全局剥离 `order:create`）。请求应 403；恢复权限后预览 200 且 ready。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法请求体 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2589/268 类通过，27.395 秒/14:42:14，零失败/错误/跳过；新增十 unit。`CheckoutPreviewAuthorityHttpIT` 首轮 1/1 通过 17.09 秒/14:41:43。新行程 13 次 HTTP=2 登录+11 应用。读后独立撤权 403；恢复后预览 200 且 ready，匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法请求体 400 保持。终态 addressId 2117145094318800898、ready true、readAfterRevocation true，模型调用 0。

6 自有 Java（4 生产修改、2 测试）、当前 31 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `8115b71e659a1a440cc518cbe8970177879a59d75217c32a167af4fa5a897d9b`，证据 `evidence/checkout-preview-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；订单创建与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
