# B05持久代际与双写底座（2026-10-27，阶段一）

> 后续进度（2026-10-27 14:27）：本文件保留该阶段验证边界；管理员HTTP/JWT与自动执行发布现已接通，880应用单测/44IT同命令通过，详见product-rebuild-http-contract.md。单品修复与系统Gate仍待。


本阶段新增可用的内部路由/故障保护及纯DDL基础，不是完整索引重建功能。没有重建受理API、后台扫描执行器、实际alias发布、调用限额执行、取消/发布鉴权或审计闭环，不关闭B05/P0。完整接续见product-rebuild-execution-plan.md。

## 变更

V17只创建ops_product_index_rebuild、ops_product_index_state和ops_product_index_rebuild_item，既有表和历史不改写。任务记录请求人/幂等key及hash、起始/目标代、维度、产品/模型调用上限、游标/租约/状态；当前代与已分配代持久化，分项记录已写版本。唯一活动namespace阻止并发构建，namespace+generation阻止失败代复用。数据初始化由未来受理事务完成，迁移无DML。

ProductIndexRoutingService在没有状态行时沿用配置代；存在时以持久当前代为准，维度不一致失败关闭。ProductSearchIndexProvisioner可为同namespace/同维度创建指定代，保持既有mapping校验。ProductIndexingService正常增量写入由静态代改为持久路由；构建期间只生成一次向量，先写building、后写active，tombstone同序且不调用模型。

未发布building的provision/写入失败或同版本不同内容冲突，可由单条SQL将任务FAILED、清building绑定，再继续active写入，保留已分配代和旧索引。进入PUBLISHING后不能这样放弃：此时alias可能已变，失败不得只推进旧active；必须由后续发布恢复逻辑核对alias。新代不可用的原文/响应不落库，固定BUILDING_INDEX_UNAVAILABLE。

writeInto是未来后台执行器的单目标内部写边界，没有HTTP调用入口；未来执行器必须另行进行租约和调用前成本约束。当前无用户能通过新接口激活building状态。

## 验证

- 新ProductIndexRoutingTests9项：默认/持久代、维度拒绝、双写顺序/单次向量、building失败回退、发布栅栏、tombstone零模型、单目标边界。
- 新ProductIndexRoutingIT5项实际MySQL/ES：双代文档及新service读取持久当前代、坏mapping失败旧代可更新、PUBLISHING不丢弃、真实严格external同版本内容冲突后放弃未发布代、SQL拒写触发器原子回滚及活动槽/代际唯一约束。
- 持久当前代2的IT切换为明确SQL夹具，不是实际alias发布或进程重启验收。所有模型向量为测试合成，生产调用不在目录/任务数据库事务内。
- 旧ProductOutboxWorkerIT6项、FlywayMigrationIT1项通过；V2→V14→V15→V17及重复运行/79业务表/旧消息媒体保留已核对。
- 当前应用全量793单测（151类）及导购1IT通过，导购155应用HTTP、45Embedding/15Chat均本机合成；原库存/显式编辑/历史/引用/回退行为不变。

目标命令12单测/12IT成功，随后全793单测/导购1IT成功；最终计793单测和13不同集成，不累加成805单测。本轮仅新写9单测/5IT，793包含并行模型设置扩展，不把它们归功或独立验收给本轮。首轮只因新测试Container通配导入冲突编译失败，未执行测试，已明确导入修复并保存日志hash。

全回归命令17m58，SmartMallApplicationTests的18个方法合计1.918s，class共988.658s主要在测试上下文/方法外；未定位该阶段额外耗时，不当作生产启动/延迟SLA。真实导购IT59.044s。

证据product-rebuild-routing-{guide-http,summary,manifest,integrity}-20261027.json：1206声明Java/构建/迁移输入与2证据归档HASHES_MATCH，11本轮源单独绑定，记录全部JUnit方法/数量/时长/hash及三次日志hash。哈希不决定系统Gate；本轮未应用既有本机/共享数据库，无外部provider/凭据/推送部署。

## 接续与部署边界

接着实现受理/当前DB管理员鉴权/幂等审计、分页执行/调用前额度/租约、READY明确发布/alias未知结果恢复和分项版本确认，再做完整HTTP重建与单品修复。默认线上索引不清空、不静默扫数据库、不自动删旧代。

完整重建启用前，所有商品writer必须升级为route-aware。混合旧二进制只写静态代不能保证新代完整；新alias激活后不能直接回滚到不识别持久代的旧应用。schema回滚保留新增表/历史，后续修复用新前向迁移；正式体量、metadata lock、磁盘容量及滚动/回切均未验。
