# Day54 真实商品与知识发布到导购引用（2026-10-26）

## 数据入口与边界

PublishedProductGuideHttpIT在隔离MySQL/Redis/MinIO/ES-IK环境中，通过真实登录、后台商品/媒体上传绑定/SKU/状态接口创建唯一商品；生产Outbox租约/worker/assembler和本机Embedding写商品索引。核验后显式切换测试商品读alias，这一步属于部署夹具，不称为自动发布。

通过知识来源接口绑定实际生成productId，再multipart上传真实UTF-8 TXT；生产知识任务租约、解析器、MinIO读取、分块、Embedding、ES写入/读回、alias初始化和任务完成生成真实chunk。随后通过publish/disable/rollback接口处理当前sourceVersion。SQL只准备两类用户/角色、目录叶分类及受审模板/hash；不直接插入或修改商品、SKU、文件、知识来源/版本/分块、消息或引用，不直接写ES业务文档。

所有模型均为本机二维合成HTTP，任务执行器显式调用，不证明调度时序/崩溃/多实例；商品零库存且确认onlyInStock=false，不将候选展示当作库存购买授权。身份与Prompt bootstrap也不是注册或Prompt管理流程验收。

## 导购和引用

同一游客经公开MERGE预览和true确认得到实际分类、预算80–120、场景通勤；五次实际guideTurn依次在上传未索引、已索引未发布、发布、停用、回滚五个状态生成。

前两次与停用时均没有可用商品专属依据；发布和回滚时引用实际product/source/version/chunk，matchingPrice=99、defaultSkuId为真实API创建SKU，场景依据绑定原引用。停用后ES文档仍在，但当前SQL发布状态阻止新引用；原流回放不重新检索/调用模型。

第五轮完成后新请求409。通过实际商品状态API下架而尚未投影时，ES仍ON_SALE，新会话导购已经被当前目录过滤为0候选；随后生产worker写OFF_SALE墓碑。原10条消息历史仍保留旧计划/引用，无当前重查或生成。

## 实际修复：主图不能丢失

首轮真实入口验收发现公开搜索有已绑定主图，导购却为空：findGuideEligibleByIds固定NULL AS cover_file_id。改为与公开卡片一致的当前媒体投影，只选IMAGE关系且文件ACTIVE、biz_type=PRODUCT_MEDIA、未删除，按主图/排序/ID取首项。

计划卡片/历史仅允许空值/空串或规范`/api/v1/files/{positive-signed-long}/content`。外部/协议相对地址、签名/查询参数、fragment、遍历、编码、0/负值/溢出ID拒绝。只保存站内入口，不保存对象存储签名、bucket或key；下载仍受当前文件ACL控制，下架后旧地址404，即使历史字符串保持原值。

## 执行证据

修复后29项定向单测和新1IT通过；全量697单测（新增1条安全封面历史测试）及旧购物/历史2IT通过。最终3个不同集成用例分两轮组成，新实际入口只计1个JUnit用例，未重复累计失败/重跑。首轮空主图失败与修复初次record访问器同名编译失败均留日志hash；本轮两份生产源码在目标成功后未再改动。

新整链40应用HTTP＋1单列本机存储GET、10Embedding/3Chat；唯一商品/SKU/来源/已登记chunk，2持久化引用。商品worker显式3次（版本3/4/5），知识executor显式1次，商品alias显式1次，不冒充应用HTTP或调度自动完成。

证据published-product-guide-{http,summary,manifest,integrity}-20261026.json；1144声明Java/构建/迁移输入/2证据HASHES_MATCH，包含并行新增文件恢复源码的当前快照，不据此声称该恢复服务已执行/验收。无迁移/正式provider/真实数据/UI/正式语义/容量或全角色G4/P0通过。
