# 真实创建商品到ES公开搜索整链

ProductCreationSearchHttpIT将已实现的商品创建、真实PNG上传/主图绑定、SKU、状态、Outbox及生产索引worker串到实际ES/IK与公开搜索；不再预置产品、文件、媒体或SKU。初始只准备合成账号/商品运营角色、空叶分类和隔离MinIO桶。

## 路径与验证门槛

- API创建DRAFT→上传合成1像素PNG并绑定主图→创建99.00启用SKU→PENDING_REVIEW。显式领取/执行生产worker后写版本3的OFF_SALE墓碑，Embedding调用0，read alias仍不存在，搜索503。
- API ON_SALE后显式执行worker，生产快照/assembler调用本机合成二维Embedding HTTP，写完整版本4文档并读回，核对商品号/标题/价格/SKU/向量。worker不会自动发布alias；此时搜索仍503。
- 全部当时待处理Outbox确认后，夹具显式调用switchReadAlias(null)，只在本次隔离命名空间发布alias。公开BM25搜索命中实际创建商品及99.00价格，真实SKU在ES文档和公开详情中核验；零库存卡片的默认SKU为空、stockAvailable=false，cover为真实上传文件的公开API链接；跟随本地合成签名GET读回原PNG字节。
- API OFF_SALE后先保留旧ON_SALE ES文档不处理，公开搜索通过当前目录复核立即过滤并indexStale=true，新公开图片入口404。再显式执行删除投影，写版本5墓碑、不再调用Embedding，alias结果为空。

墓碑只标记投影不可售，不物理删除文件或ES索引。搜索模式固定BM25，因此唯一的模型HTTP用于商品索引向量，不是查询语义排名验收。无库存预置，SKU库存0；不能称有货筛选或完整购物验收。

## 执行边界

worker由测试显式调用，alias也是读回后的隔离部署夹具；不冒充周期调度或真实部署批准。ES、MySQL、Redis、MinIO和合成模型均为本地隔离实例/端口，主容器禁拉镜像、ES GeoIP禁下载，上传暂存/必要补偿及容器清理按具体运行时范围批准。

不调用正式provider、不写业务开发/生产库，不读取env/认证文件，不复制前端或共享target。未修改另一聊天正在开发的RAG引用/知识/安全/审计代码；应用源码来自当次普通文件快照，不是持续共享工作区锁。

证据为evidence/product-creation-search-{http,summary,build-inputs,manifest,freshness}-20261025.json。应用HTTP、本地签名存储GET、合成Embedding HTTP和内部worker/alias步骤分别记录，不合并为全部业务HTTP。原ProductPublicationHttpIT的故障/重试及ProductMediaJourneyHttpIT的MIME/权限等已有切片不无目的重跑。

实际数量和通过范围以summary及源码清单为准。正式索引/数据、provider/语义质量、索引worker调度、多实例租约崩溃、容量、UI与系统P0仍待独立验证，不能因正常整链可执行就提前关闭G4/P0。
