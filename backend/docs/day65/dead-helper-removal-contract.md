# 未使用私有助手清理

2026-11-02，延续当前用户读口径。购物车、资料、地址、品牌写、商品媒体写、SKU 写在改为当前授权复核后，仍留有不再被调用的私有助手。本项只删除这些死代码，不改既有 HTTP 语义、路由、DDL 或当前授权窗口。不触待批 Embedding。售后仍属 P1。分类写 `requireForUpdate(id, actor)` 仍在使用，本项不删。

## 行为

删除：`CartService.lockOwnedCart`、`CartService.validateAvailableQuantity`、`UserProfileService.requireActive`、`UserAddressService.requireActiveUser`、`UserAddressService.requireOwnedAddress`、`BrandWriteService.requireForUpdate`、`ProductMediaWriteService.requireEditableProduct`、`ProductMediaWriteService.requireFile`、`ProductSkuWriteService.requireEditableProduct`。公开方法、当前授权复核、错误码保持。

本项不是安全窗口切片，不宣称撤权互斥。

## 验证设计

新增八项反射断言：上述私有方法名不再出现在对应服务的声明方法集合中。既有购物车加购、资料读、地址列表、品牌写、媒体写、SKU 写 unit 回归保持。无新 HTTP IT，因为没有新 JWT 窗口。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2672/277 类通过，24.871 秒/15:39:46，零失败/错误/跳过；新增八 unit。HTTP 不适用，applicationRequests 0。模型调用 0。

7 自有 Java（6 生产修改、1 测试）、当前 32 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `bc59dc605c559663d7a05ec646e6df7d53a01938a21d7637c2074760be85fe72`，证据 `evidence/dead-helper-removal-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
