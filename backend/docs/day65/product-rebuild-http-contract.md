# B05管理员HTTP与自动重建发布契约（2026-10-27，HTTP及自动调度已验证）

后续单品修复阶段已验证，见product-single-repair-contract.md；本文880/44与单品待办为原全量HTTP阶段记录，保留其证据边界。

实现六个明确资源操作：预览、游标历史、详情、确认受理、确认取消、明确发布。URL只加入限定GET/POST规则，未知路径继续deny；方法维护权限与应用层当前DB ACTIVE平台管理员/维护授权双重保护。现有其他后台规则保持。

请求仅固定闭合JSON，重复字段/尾随值/未知字段/错误类型或额外query拒绝；UUID/正ID及分页范围规范化。来源/目标代与模型指纹由预览/详情复制复核，不允许任意索引或provider输入。REBUILD与PUBLISH分别确认，cancel为唯一confirmed=true。返回JSON/no-store，不暴露租约/请求hash/namespace/provider；独立OpenAPI schema及bearerAuth避免与既有分页响应混淆。具体字段/状态码见public-api-v1 7.24。

自动执行链沿用已有默认关闭开关、60秒构建/发布租约、独立心跳、保守模型预留及新代双写；HTTP控制器不调用worker或直接切alias。READY必须另行PUBLISH，未知结果按actual alias恢复，分项确认完成才PUBLISHED并释放活动namespace。取消终态不退还额度，失败代不复用，历史请求重放不新建工作。单品修复不以该全量资源冒充。

已通过定向33单测/架构检查（新增9控制器/2历史服务用例）。HTTP候选用真实MySQL/Redis/ES/MinIO与本机模型，实际登录JWT、创建23件商品/主图/SKU、自动索引、构建中取消/心跳、新代完整扫描/明确发布/跨20项确认、检索与导购、后续增量及下架。仅身份/参考类目/提示模板和初始部署alias为夹具，不手动推进worker。

当前同一命令880应用单测/163类及44IT全部通过，Maven8m27、2026-10-27 14:27:19结束；新16unit/1HTTPIT，目标33/38及此前独立HTTP1+商品编辑4被当前结果覆盖，不重复累加。880含15项并行Embedding超时配置新增和既有配置用例，不全归本轮；并行EmbeddingTimeoutSettingsHttpIT只编译、未被本轮选中。

真实HTTP1IT目前记录80应用请求（含3登录/1OpenAPI）及1本机签名存储GET，6Embedding/1Chat全部本机。23件商品通过HTTP创建，含22草稿tombstone；第一构建在真实模型请求中取消，后续新代完整扫描并由自动发布器切到第三代，跨20项确认23分项。读alias在READY前不变，发布不新增向量。图片、搜索及导购读取真实创建商品；后续编辑/下架分别自动追到新代业务5/6，旧索引seq_no不变。SQL撤权/恢复、连接池故障为显式夹具，维护grant但非平台role的真实JWT仍403。

实际发现并修复：通用编辑的JDBC brand_id NULL映射错误导致0品牌外键失败，且ON_SALE编辑缺少Outbox。现在保持NULL，编辑与PRODUCT_UPSERT同事务；真实触发器拒绝事件时503且商品内容/版本/事件均回滚，解除后普通自动worker只写持久新代。DRAFT/OFF_SALE不增加投影事件，旧未投影编辑不自动追溯计费。

失败记录保留：首轮分页显式null假设、次轮初始guide revision空串是测试夹具错误；第三轮新增OpenAPI响应形状检查失败，随后使用唯一DTO名、明确JSON媒体并支持既有通配媒体解析，未移除形状断言。第四轮真实商品编辑500为生产缺陷，不能归为测试假设。新增编辑单测初误用payload() accessor导致编译失败，修正payloadJson()后38通过；未把未执行/失败轮算作新通过数。

功能仍默认关闭，未迁移既有库、未使用真实provider/秘密或推送部署；正式质量/UI/容量、多进程故障及单品修复继续待，B05/G3/G4/P0不关闭。


证据product-rebuild-http-*20261027绑定1254 Java/SQL/build输入和10份证据，独立HASHES_MATCH；11本轮源另列，另有10个并行新增源码，不归本轮新写。正常完整HTTP completed=true；失败attempt2/3/4独立保留，最初分页失败没有HTTP保存文件，不重造请求计数。原始XML环境、JWT、密码、对象签名URL不归档，gate=NOT_EVALUATED。

当前44IT组成：发布13/旧执行10/增量6/路由5/原商品编辑4/真实V17存量升级1/迁移1/导购1/创建检索1/原自动商品知识导购1/新重建HTTP1。其他HTTP分别为导购155应用、商品创建检索19应用+1本机存储、原自动商品知识34应用；本轮新HTTP80+1不能与这些混为一场验收。旧索引保留，V17/V18 checksum不改，现有数据库未升级。

完整回归中多个HTTP类结束附近记录Tomcat AsynchronousCloseException；具名类AFTER_CLASS关闭上下文，与套接字关闭一致；对应类断言均通过，保留日志hash，不推断生产SLA。默认关闭、同契约route-aware全writer和有效旧alias等前提不变。接续真正的单品修复，不以重复旧Outbox或全量重建费用冒充单品成本；B05/UI/正式质量/容量与G3/G4/P0继续部分完成。
