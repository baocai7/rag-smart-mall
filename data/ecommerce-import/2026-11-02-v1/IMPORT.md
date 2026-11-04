# 从快照到商城草稿

核对基线：2026-11-02 工作区的后端实现。现有 [种子说明](../../../backend/deploy/seed/README.md) 记载 12 个演示 SPU、25 个演示 SKU；这是文件内容，不代表当前数据库行数。本包不使用 `DEMO-*`、种子的固定 ID、示例图片或仓库库存。

| 输入 | 目标 | 映射决策 |
|---|---|---|
| 大陆 36 个型号 | `POST /api/v1/admin/products` → `mall_product` | `productNo` 为包内稳定编号 `ECN-*`（不是厂商货号）；`title` 为识别名。只输出 4 个请求字段：`productNo,title,categoryId,brandId`。服务生成主键、记录 actor，新建 DRAFT |
| 类目码、品牌码 | `categoryId`、`brandId` → `mall_category.id`、`mall_brand.id` | 6 个叶类目和 5 个品牌使用 [本地字典](release/cn-taxonomy.json)。先在目标环境按业务含义查重并映射到未删除记录；空模板不是实际 ID。缺字典项时可由管理端另建：类目请求为 `code/name/parentId?/sort?`，品牌为 `code/name/description?/sort?`，新建时均 DISABLED |
| 58 条具名配置、4 条型号价、4 条起价 | 独立价格观察；将来才可能对应 `mall_sku` | 配置中可能缺颜色或渠道子 SKU；不能仅凭 RAM/容量当作唯一可卖 SKU。型号价、起价不属于具体 SKU。保留原币种、来源版本、历史事件日期 |
| 单件价、商户及优惠 | 香港报价旁表 | 原始 `code` 是价格监测编号，不是国际条码；HKD 不转 CNY，不写商城两种价格字段。类目和品牌不默认与大陆合并 |
| 经另一轮授权取得的商家供货表 | `POST /api/v1/admin/products/{productId}/skus` → `mall_sku`、`mall_sku_spec` | 需本店采用的有效人民币单价、精确商家 SKU 映射、适用重量、类目规格模板和真实 `productVersion`。金额是字符串，`salePrice` 必填，`marketPrice` 可空；空缺不补 0。没有这些材料时，本包生成 **0 个 SKU 请求** |
| 库存、图片、售后、搜索索引 | 库存/媒体/状态/索引各自的现有业务流 | 没有来源就留空。净含量或裸机重量不自动当作业务重量；品牌照片不随价格资料授权。这些数据不通过目录包写入 |

**离线生成草稿请求。** 将 [ID 映射模板](release/cn-id-map.template.json) 另存至本地任务临时目录，用已核实的目标 ID 替换全部 `null`。模板里的码是包内字典键；仍应按照已有品牌、类目含义映射，不因码不同重复建品牌。然后在版本目录运行：

```sh
python3 -B prepare.py --drafts /path/to/reviewed-id-map.json
```

程序先复核固定快照，映射必须与本包字典完整对应、组内唯一，值须是正的 64 位有符号整数。结果以 JSON Lines 打印到标准输出：`method,path,body` 和行外的 `sourceUrl,licence`。真正的请求体仅为 `body`；包不提供提交命令。大整数应按整数无损处理。映射必须人工对应实际环境；离线校验不能证明该 ID 存在、未删除或拥有正确语义。

**日后试导。** 取得对具体目标环境和商品范围的写入授权后，优先在独立测试库通过现有管理 API 导入。账号需要 `catalog:manage`。以 `productNo` 核已存在项并保存“源键、源版本、目标 ID、目标版本、请求体摘要”的回执；同键同内容跳过，不自动覆盖手改资料。遇唯一键冲突或响应丢失，先按商品编号复查并核对字段，有歧义则暂停。验证列表和详情、状态 DRAFT、没有库存或上架事件；不要用直接 SQL 或修改 Flyway 种子代替此流程。

**将来接 SKU。** 先核来源/展示授权、有效期、币种、区域、店铺身份及价格是否含券/国补/会员条件，再由商家确认本店定价。大陆平台某日的报价也不自动成为本店 `salePrice`。`skuCode` 全局唯一，条码可空；`specs` 要用当前类目 SKU 模板的数值 `attributeId` 和允许的 `value`（含必填项），服务端按规范化规格哈希防重。仅 DRAFT 或 OFF_SALE 可改 SKU；逐次取回新 `productVersion`，禁止猜测下一版本或盲重放。若仅准备草稿，须显式设 `enabled:false`，接口默认会启用。价格来源表独立留存。任何库存、上架、修复索引或外部发布均不在本次导入范围内。

**契约出处与并行归属。** [商品请求](../../../backend/smart-mall-app/src/main/java/com/example/smartmall/catalog/api/CreateProductRequest.java)、[商品写入](../../../backend/smart-mall-app/src/main/java/com/example/smartmall/catalog/infrastructure/JdbcProductWriteRepository.java)、[SKU 请求](../../../backend/smart-mall-app/src/main/java/com/example/smartmall/catalog/api/CreateProductSkuRequest.java)、[SKU 规格/并发校验](../../../backend/smart-mall-app/src/main/java/com/example/smartmall/catalog/application/ProductSkuWriteService.java)、[基线表结构](../../../backend/smart-mall-app/src/main/resources/db/migration/V1__baseline_schema.sql)。现有 API 足以创建目录草稿，本次需要的公共代码改动为 **零**。若之后要求在产品内查看多来源价格历史，需另行设计独立报价表与查询（币种/区域/商户/采价时间/许可/有效期），涉及后端 catalog、未来新增迁移和展示；不应重载 `mall_sku.market_price`。如需把外部报价纳入搜索排序，还涉及 search 的定价口径与索引；须与相应负责人单独对齐。
