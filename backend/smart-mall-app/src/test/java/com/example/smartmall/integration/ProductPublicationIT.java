// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.*;
// 引入商品目录与媒体业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.catalog.application.ProductSearchVersionService;
// 引入商品目录与媒体业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.catalog.infrastructure.JdbcProductSearchVersionRepository;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.domain.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.*;
// 引入业务错误码与可判定异常相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.error.ErrorCode;
// 引入追踪标识生成相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.*;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.*;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.*;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.*;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.transaction.support.TransactionTemplate;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.GenericContainer;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.MySQLContainer;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;

// 使用实际准入、回填与发布服务，轮询时点、当前主体和故障由夹具明确控制。
/** Real production admission, backfill and publication services. Explicit poll/principal/fault fixtures. */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 验证商品索引发布与别名切换恢复的集成行为。
class ProductPublicationIT {
    // 保存 MySQL 测试容器、MySQL 测试容器，供本类场景共享。
    @Container static final MySQLContainer<?> MYSQL=ProductRebuildExecutionIT.MYSQL;
    // 保存 Elasticsearch 测试容器、Elasticsearch 测试容器，供本类场景共享。
    @Container static final GenericContainer<?> ES=ProductRebuildExecutionIT.ES;
    // 复用真实数据库、索引、模型与重建服务夹具，供发布或清理场景组合。
    final ProductRebuildExecutionIT f=new ProductRebuildExecutionIT();
    // 保存 responseLossAliasUpdates、任务租约服务、gateway、任务执行器、任务轮询调度器，供后续测试步骤使用。
    // 保存 responseLossAliasUpdates，供后续测试步骤使用。
    // 保存 任务租约服务，供后续测试步骤使用。
    // 保存 gateway，供后续测试步骤使用。
    // 保存 任务执行器，供后续测试步骤使用。
    // 保存 任务轮询调度器，供后续测试步骤使用。
    int responseLossAliasUpdates;ProductPublicationLeaseService leases;ProductIndexPublication gateway;ProductPublicationExecutor executor;ProductPublicationScheduler scheduler;
    // 初始化共享测试依赖、数据库结构和客户端。
    @BeforeAll static void setup()throws Exception{
        // 初始化共享测试依赖、数据库结构和客户端。
        ProductRebuildExecutionIT.setup();
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        db().update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (950003,'rebuild_publisher','synthetic-unused','Synthetic publisher','ACTIVE')");
        // 向用户角色关联授予 PLATFORM_ADMIN，使当前数据库角色成为权限校验依据。
        db().update("INSERT INTO sys_user_role(user_id,role_id) SELECT 950003,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
    }
    // 为当前用例重建独立索引夹具并装配发布服务。
    // 建立当前用例隔离的合成数据与服务依赖。
    // 组装真实索引发布服务及其事务依赖。
    @BeforeEach void setupCase()throws Exception{f.fixture();wirePublication();}
    // 装配实际发布准入、租约和执行服务。
    void wirePublication(){
        // 装配搜索版本确认服务，只在索引结果被核对后推进 MySQL 确认版本。
        var versions=tx(new ProductSearchVersionService(new JdbcProductSearchVersionRepository(db())));
        // 装配发布租约服务，隔离并发发布者并约束确认提交。
        leases=tx(new ProductPublicationLeaseService(f.repository,versions,f.catalog,new TraceIdGenerator(),Clock.systemUTC()));
        // 创建 ElasticsearchProductIndexPublication，操作或观察真实测试物理索引。
        gateway=new ElasticsearchProductIndexPublication(ProductRebuildExecutionIT.es,f.indexes);
        // 组合发布租约、索引核验和别名操作，执行实际切换及结果未知恢复。
        executor=tx(new ProductPublicationExecutor(leases,gateway,f.catalog,f.indexes,new ProductSearchIndexProperties(1,2,"ik_smart"),f.descriptor,f.properties,f.heartbeat,Clock.systemUTC()));
        // 装配发布轮询入口，推进待发布任务及远程结果未知时的恢复核对。
        scheduler=new ProductPublicationScheduler(leases,executor,f.indexes);
    }
    // 释放用例屏障并回收当前测试线程。
    // 参数 info：测试方法的名称等元信息。
    @AfterEach void after(TestInfo info)throws Exception{
        // 关闭当前资源或释放并发许可证。
        // 保存 当前场景最后一条任务记录，供后续测试步骤使用。
        f.close(info);int last=ProductRebuildExecutionIT.evidence.size()-1;
        // 创建保留插入顺序的验收事实映射。
        var facts=new LinkedHashMap<String,Object>(ProductRebuildExecutionIT.evidence.get(last));
        // 记录活跃索引代际、aliasTargets、responseLossAliasUpdates，供最终验收证据核对。
        // 记录活跃索引代际，供最终验收证据核对。
        // 记录aliasTargets，供最终验收证据核对。
        // 记录responseLossAliasUpdates，供最终验收证据核对。
        facts.put("activeGeneration",active());facts.put("aliasTargets",alias());facts.put("responseLossAliasUpdates",responseLossAliasUpdates);
        // 记录originalIndexRetained，供最终验收证据核对。
        facts.put("originalIndexRetained",ProductRebuildExecutionIT.es.indices().exists(r->r.index(f.namespace+"_product_v1")).value());
        // 设置原子状态或故障模式。
        ProductRebuildExecutionIT.evidence.set(last,facts);
    }
    // 释放测试创建的连接、传输层或线程资源。
    @AfterAll static void close()throws Exception{
        // 创建本次验收证据的父目录，供结果写出。
        // 确定当前场景的验收证据或合成资源文件路径。
        var path=Path.of("target/gates/product-rebuild-publication-db.json");Files.createDirectories(path.toAbsolutePath().getParent());
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        ProductRebuildExecutionIT.JSON.writerWithDefaultPrettyPrinter().writeValue(path.toFile(),Map.of("cases",ProductRebuildExecutionIT.evidence,"scope","Real MySQL/ES, actual local embedding adapter, full backfill then explicit publication/alias reconciliation/version acknowledgement","limitations","Manual production poll invocation and current-principal/SQL lease/permission/trigger/alias fault fixtures; service rewiring is not OS process crash or operator HTTP/JWT"));
        // 按 (ProductRebuildExecutionIT.provider!=null) 条件决定是否处理当前请求或退出等待。
        // 请求中断测试线程池任务并关闭执行器。
        // 按 (ProductRebuildExecutionIT.transport!=null) 条件决定是否处理当前请求或退出等待。
        if(ProductRebuildExecutionIT.provider!=null)ProductRebuildExecutionIT.provider.stop(0);ProductRebuildExecutionIT.PROVIDER_THREADS.shutdownNow();if(ProductRebuildExecutionIT.transport!=null)ProductRebuildExecutionIT.transport.close();
    }
    // 返回共享重建夹具使用的真实 JDBC 模板。
    static org.springframework.jdbc.core.JdbcTemplate db(){return ProductRebuildExecutionIT.jdbc;}
    // 给测试手动创建的服务附加 Spring 事务代理。
    // 参数 value：本次设置或核对的目标值。
    static <T>T tx(T value){return ProductRebuildExecutionIT.transactional(value);}
    // 通过实际构建流程得到 READY 任务。
    // 提交显式操作确认并申请任务。
    // 轮询重建工作直到达到有界终态。
    // 断言 f.job(id)含有键值 "status","READY"。
    // 返回当前测试记录标识，供场景后续操作或断言复用。
    long ready(){long id=f.request();f.finish(id);assertThat(f.job(id)).containsEntry("status","READY");return id;}
    // 在事务内确认索引结果并推进商品搜索版本。
    // 参数 id：当前操作的业务主键。
    // 读取指定业务资源详情。
    // 构造 ProductRebuildPublishCommand，显式绑定请求标识、预期版本与操作确认，并返回该测试对象。
    ProductRebuildPublishCommand confirm(long id){var v=f.service.detail(id);return new ProductRebuildPublishCommand(v.sourceGeneration(),v.targetGeneration(),v.contractFingerprint(),"PUBLISH");}
    // 发起显式发布并进入后续执行或恢复流程。
    // 参数 id：当前操作的业务主键。
    void begin(long id){assertThat(f.service.requestPublication(id,confirm(id)).status()).isEqualTo("PUBLISHING");}
    // 将任务的重试或租约时间调为可处理状态。
    // 参数 id：当前操作的业务主键。
    void due(long id){db().update("UPDATE ops_product_index_rebuild SET next_attempt_at=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE id=?",id);}
    // 读取实际 Elasticsearch 读别名所关联的物理索引集合。
    Set<String> alias()throws Exception{return ProductRebuildExecutionIT.es.indices().getAlias(r->r.name(f.namespace+"_product_read")).result().keySet();}
    // 核对读别名确实指向指定物理代际。
    // 参数 generation：待观察或操作的索引代际。
    void aliasIs(int generation)throws Exception{assertThat(alias()).containsExactly(f.namespace+"_product_v"+generation);}
    // 读取当前活跃索引代际。
    int active(){return db().queryForObject("SELECT active_generation FROM ops_product_index_state WHERE namespace=?",Integer.class,f.namespace);}
    // 核对任务已发布并记录发布事实。
    // 参数 id：当前操作的业务主键。
    // 断言 f.job(id)含有键值 "status","PUBLISHED"。
    // 断言 active()等于 f.service.detail(id。
    // 核对读别名实际指向预期代际。
    // 断言 商品索引重建逐项清单记录数为零。
    void published(long id)throws Exception{assertThat(f.job(id)).containsEntry("status","PUBLISHED");assertThat(active()).isEqualTo(f.service.detail(id).targetGeneration());aliasIs(active());assertThat(db().queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild_item WHERE job_id=? AND acknowledged=0",Integer.class,id)).isZero();}
    // 读取或断言外部调用计数，核对重试与幂等性。
    int calls(){return ProductRebuildExecutionIT.REQUESTS.get();}
    // 通过测试夹具修改读别名，模拟发布阶段的远程状态。
    // 参数 from：历史发布来源代际；to：历史发布目标代际。
    void changeAlias(int from,int to)throws Exception{ProductRebuildExecutionIT.es.indices().updateAliases(r->r.actions(a->a.remove(v->v.index(f.namespace+"_product_v"+from).alias(f.namespace+"_product_read").mustExist(true))).actions(a->a.add(v->v.index(f.namespace+"_product_v"+to).alias(f.namespace+"_product_read").isWriteIndex(false).filter(q->q.term(t->t.field("status").value("ON_SALE"))))));}

    // 验证显式发布切换别名并确认状态，后续增量写使用持久化的新代际。
    @Test void explicitPublishSwitchesAliasAcknowledgesAndNextIncrementalUsesPersistedGeneration()throws Exception{
        // 通过实际构建流程得到 READY 任务。
        // 读取或断言外部调用计数，核对重试与幂等性。
        // 确认已读回的索引版本并推进数据库结果。
        // 按命名空间与代际计算测试物理索引名。
        long id=ready();int before=calls();var command=confirm(id);var old=ProductRebuildExecutionIT.es.get(r->r.index(f.namespace+"_product_v1").id("88010001"),Map.class);
        // 断言 active()等于 1。
        // 发起显式发布并进入后续执行或恢复流程。
        // 核对读别名实际指向预期代际。
        // 轮询实际调度器，使当前可领取任务进入执行。
        // 核对任务已发布并记录发布事实。
        // 断言 calls()等于 before。
        begin(id);aliasIs(1);assertThat(active()).isEqualTo(1);scheduler.poll();published(id);assertThat(calls()).isEqualTo(before);
        // 断言 f.service.requestPublication(id,command).status()等于 "PUBLISHED"。
        // 轮询实际调度器，使当前可领取任务进入执行。
        // 断言 操作审计记录数等于 1。
        assertThat(f.service.requestPublication(id,command).status()).isEqualTo("PUBLISHED");scheduler.poll();assertThat(db().queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REBUILD_PUBLISH_REQUESTED' AND target_id=?",Integer.class,Long.toString(id))).isEqualTo(1);assertThat(db().queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REBUILD_PUBLISHED' AND target_id=?",Integer.class,Long.toString(id))).isEqualTo(1);
        // 断言 商品记录数等于 12。
        assertThat(db().queryForObject("SELECT COUNT(*) FROM mall_product WHERE search_version=2 AND version=2",Integer.class)).isEqualTo(12);
        // 断言 版本 字段值等于 3L。
        // 更新商品的 version=3，构造当前测试需要的状态或故障条件。
        // 将当前商品事实写入索引代际。
        // 断言 ProductRebuildExecutionIT.es.get(r->r.index(f.namespace+"_product_v1").id("88010001"),Map.clas…等于 old.seqNo()。
        db().update("UPDATE mall_product SET version=3 WHERE id=88010001");f.indexing.write(f.catalog.snapshot(88010001).orElseThrow());assertThat(((Number)ProductRebuildExecutionIT.es.get(r->r.index(f.namespace+"_product_v2").id("88010001"),Map.class).source().get("version")).longValue()).isEqualTo(3L);assertThat(ProductRebuildExecutionIT.es.get(r->r.index(f.namespace+"_product_v1").id("88010001"),Map.class).seqNo()).isEqualTo(old.seqNo());
    }
    // 在别名已切换后拒绝 SQL 激活，验证重建服务后可依据已发生事实恢复。
    @Test void aliasSwitchedButSqlActivationRejectedRecoversWithNewServicesDespiteRevocation()throws Exception{
        // 通过实际构建流程得到 READY 任务。
        // 发起显式发布并进入后续执行或恢复流程。
        // 按当前租约规则领取待处理任务。
        // 读取或断言外部调用计数，核对重试与幂等性。
        long id=ready();begin(id);var claim=leases.claim(f.namespace,"first-publisher").orElseThrow();int before=calls();
        // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
        db().execute("CREATE TRIGGER reject_rebuild_activation BEFORE UPDATE ON ops_product_index_state FOR EACH ROW BEGIN IF NEW.active_generation<>OLD.active_generation THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic activation rejection'; END IF; END");
        // 进入需要故障恢复或异常断言保护的测试步骤。
        // 绑定本次调用的参数：executor.execute(claim；所属方、记录范围和预期值由当前场景明确给定。
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        try{executor.execute(claim);}finally{db().execute("DROP TRIGGER reject_rebuild_activation");}
        // 断言 active()等于 1。
        // 核对读别名实际指向预期代际。
        // 断言 f.job(id)含有键值 "status","PUBLISHING"。
        // 断言 商品的 search_version 查询值为零。
        // 断言 商品索引代际路由状态的 building_job_id 查询值等于 id。
        aliasIs(2);assertThat(active()).isEqualTo(1);assertThat(f.job(id)).containsEntry("status","PUBLISHING").containsEntry("error_code","PUBLISH_DEPENDENCY_UNAVAILABLE");assertThat(db().queryForObject("SELECT search_version FROM mall_product WHERE id=88010001",Integer.class)).isZero();assertThat(db().queryForObject("SELECT building_job_id FROM ops_product_index_state WHERE namespace=?",Long.class,f.namespace)).isEqualTo(id);
        // 断言 f.job(id)含有键值 "status","PUBLISHED"。
        // 更新用户账户的 status='DISABLED'，构造当前测试需要的状态或故障条件。
        // 将任务的重试或租约时间调为可处理状态。
        // 组装真实索引发布服务及其事务依赖。
        // 轮询实际调度器，使当前可领取任务进入执行。
        // 断言 active()等于 2。
        // 核对读别名实际指向预期代际。
        // 断言 calls()等于 before。
        // 断言 leases.activate(claim)为假。
        db().update("UPDATE sys_user SET status='DISABLED' WHERE id=950001");due(id);wirePublication();scheduler.poll();assertThat(f.job(id)).containsEntry("status","PUBLISHED");assertThat(active()).isEqualTo(2);aliasIs(2);assertThat(calls()).isEqualTo(before);assertThat(leases.activate(claim)).isFalse();
    }
    // 让发布确认失败，验证版本和逐项确认回滚并保留活跃槽位等待恢复。
    @Test void acknowledgementFailureRollsBackVersionAndItemAndKeepsActiveSlotUntilRecovery()throws Exception{
        // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
        // 通过实际构建流程得到 READY 任务。
        // 发起显式发布并进入后续执行或恢复流程。
        // 读取或断言外部调用计数，核对重试与幂等性。
        long id=ready();begin(id);int before=calls();db().execute("CREATE TRIGGER reject_rebuild_ack BEFORE UPDATE ON ops_product_index_rebuild_item FOR EACH ROW BEGIN IF NEW.acknowledged=1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic acknowledgement rejection'; END IF; END");
        // 进入需要故障恢复或异常断言保护的测试步骤。
        // 轮询实际调度器，使当前可领取任务进入执行。
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        try{scheduler.poll();}finally{db().execute("DROP TRIGGER reject_rebuild_ack");}
        // 断言 active()等于 2。
        // 核对读别名实际指向预期代际。
        // 断言 f.job(id)含有键值 "status","PUBLISHING"。
        // 断言 商品的 search_version 查询值为零。
        // 断言 商品索引重建逐项清单的 SUM(acknowledged) 查询值为零。
        // 断言 商品索引代际路由状态的 building_job_id 查询值为空。
        aliasIs(2);assertThat(active()).isEqualTo(2);assertThat(f.job(id)).containsEntry("status","PUBLISHING");assertThat(db().queryForObject("SELECT search_version FROM mall_product WHERE id=88010001",Integer.class)).isZero();assertThat(db().queryForObject("SELECT SUM(acknowledged) FROM ops_product_index_rebuild_item WHERE job_id=?",Integer.class,id)).isZero();assertThat(db().queryForObject("SELECT building_job_id FROM ops_product_index_state WHERE namespace=?",Long.class,f.namespace)).isNull();
        // 构造 ProductRebuildCommand，显式绑定请求标识、预期版本与操作确认。
        // 核对操作被拒绝时的具体业务错误码。
        // 断言 商品索引代际路由状态的 last_allocated_generation 查询值等于 2。
        var next=new ProductRebuildCommand(UUID.randomUUID(),2,f.command.expectedContractFingerprint(),12,3,"REBUILD");f.code(()->f.service.request(next),ErrorCode.STATE_CONFLICT);assertThat(db().queryForObject("SELECT last_allocated_generation FROM ops_product_index_state WHERE namespace=?",Integer.class,f.namespace)).isEqualTo(2);
        // 断言 calls()等于 before。
        // 将任务的重试或租约时间调为可处理状态。
        // 组装真实索引发布服务及其事务依赖。
        // 轮询实际调度器，使当前可领取任务进入执行。
        // 核对任务已发布并记录发布事实。
        due(id);wirePublication();scheduler.poll();published(id);assertThat(calls()).isEqualTo(before);
    }
    // 遇到意外别名时保持任务等待且不删除别名，显式恢复夹具后可继续。
    @Test void unexpectedAliasIsHeldWithoutRemovingItAndCanRecoverAfterExplicitFixtureRestoration()throws Exception{
        // 断言 active()等于 1。
        // 通过实际构建流程得到 READY 任务。
        // 发起显式发布并进入后续执行或恢复流程。
        // 读取或断言外部调用计数，核对重试与幂等性。
        // 初始化指定代际的物理索引。
        // 用夹具改变读别名以构造远程故障窗口。
        // 轮询实际调度器，使当前可领取任务进入执行。
        // 核对读别名实际指向预期代际。
        // 断言 f.job(id)含有键值 "status","PUBLISHING"。
        // 将任务的重试或租约时间调为可处理状态。
        // 核对任务已发布并记录发布事实。
        // 断言 calls()等于 before。
        long id=ready();begin(id);int before=calls();f.indexes.provisionVersion(3);changeAlias(1,3);scheduler.poll();aliasIs(3);assertThat(active()).isEqualTo(1);assertThat(f.job(id)).containsEntry("status","PUBLISHING").containsEntry("error_code","PUBLISH_ALIAS_CONFLICT");changeAlias(3,1);due(id);scheduler.poll();published(id);assertThat(calls()).isEqualTo(before);
    }
    // 验证切换前当前目录版本已进入构建索引，发布确认不会降低搜索版本。
    @Test void currentCatalogVersionMustReachBuildingBeforeSwitchAndAcknowledgementNeverRegresses()throws Exception{
        // 断言 f.job(id)含有键值 "error_code","PUBLISH_COVERAGE_INCOMPLETE"。
        // 通过实际构建流程得到 READY 任务。
        // 发起显式发布并进入后续执行或恢复流程。
        // 更新商品的 version=3，构造当前测试需要的状态或故障条件。
        // 轮询实际调度器，使当前可领取任务进入执行。
        // 核对读别名实际指向预期代际。
        long id=ready();begin(id);db().update("UPDATE mall_product SET version=3 WHERE id=88010001");scheduler.poll();aliasIs(1);assertThat(f.job(id)).containsEntry("error_code","PUBLISH_COVERAGE_INCOMPLETE");
        // 断言 versions.acknowledge(88010001,3)等于 3。
        // 将当前商品事实写入索引代际。
        // 装配搜索版本确认服务，只在索引结果被核对后推进 MySQL 确认版本。
        // 断言 versions.acknowledge(88010001,3)为真。
        // 读取或断言外部调用计数，核对重试与幂等性。
        // 将任务的重试或租约时间调为可处理状态。
        // 轮询实际调度器，使当前可领取任务进入执行。
        // 核对任务已发布并记录发布事实。
        // 断言 商品的 search_version 查询值等于 3。
        // 断言 商品的 version 查询值等于 3。
        // 断言 calls()等于 before。
        f.indexing.write(f.catalog.snapshot(88010001).orElseThrow());var versions=tx(new ProductSearchVersionService(new JdbcProductSearchVersionRepository(db())));new TransactionTemplate(ProductRebuildExecutionIT.manager).executeWithoutResult(s->assertThat(versions.acknowledge(88010001,3)).isTrue());int before=calls();due(id);scheduler.poll();published(id);assertThat(db().queryForObject("SELECT search_version FROM mall_product WHERE id=88010001",Integer.class)).isEqualTo(3);assertThat(db().queryForObject("SELECT version FROM mall_product WHERE id=88010001",Integer.class)).isEqualTo(3);assertThat(calls()).isEqualTo(before);
    }
    // 验证发布者撤权后不能切换别名，直到另一名当前管理员显式重新授权。
    @Test void revokedPublisherCannotSwitchUntilAnotherCurrentAdminExplicitlyReauthorizes()throws Exception{
        // 断言 f.job(id)含有键值 "error_code","PUBLISH_PERMISSION_REVOKED"。
        // 通过实际构建流程得到 READY 任务。
        // 确认已读回的索引版本并推进数据库结果。
        // 发起显式发布并进入后续执行或恢复流程。
        // 按当前租约规则领取待处理任务。
        // 更新用户账户的 status='DISABLED'，构造当前测试需要的状态或故障条件。
        // 绑定本次调用的参数：executor.execute(old；所属方、记录范围和预期值由当前场景明确给定。
        // 核对读别名实际指向预期代际。
        // 设置原子状态或故障模式。
        // 绑定本次调用的参数：f.service.requestPublication(id,command；所属方、记录范围和预期值由当前场景明确给定。
        // 断言 商品索引重建任务的 published_by 查询值等于 950003L。
        // 断言 leases.activate(old)为假。
        // 读取或断言外部调用计数，核对重试与幂等性。
        // 轮询实际调度器，使当前可领取任务进入执行。
        // 核对任务已发布并记录发布事实。
        // 断言 calls()等于 before。
        // 断言 操作审计记录数等于 1。
        long id=ready();var command=confirm(id);begin(id);var old=leases.claim(f.namespace,"revoked-publisher").orElseThrow();db().update("UPDATE sys_user SET status='DISABLED' WHERE id=950001");executor.execute(old);aliasIs(1);assertThat(f.job(id)).containsEntry("error_code","PUBLISH_PERMISSION_REVOKED");f.actor.set(950003);f.service.requestPublication(id,command);assertThat(db().queryForObject("SELECT published_by FROM ops_product_index_rebuild WHERE id=?",Long.class,id)).isEqualTo(950003L);assertThat(leases.activate(old)).isFalse();int before=calls();scheduler.poll();published(id);assertThat(calls()).isEqualTo(before);assertThat(db().queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REBUILD_PUBLICATION_REAUTHORIZED' AND target_id=?",Integer.class,Long.toString(id))).isEqualTo(1);
    }
    // 让发布准入审计失败，验证任务保持 READY 且不留下发布者。
    @Test void publishAdmissionAuditRejectionLeavesReadyAndNoPublisher()throws Exception{
        // 断言 f.job(id)含有键值 "status","READY"。
        // 通过实际构建流程得到 READY 任务。
        // 确认已读回的索引版本并推进数据库结果。
        // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
        // 核对操作被拒绝时的具体业务错误码。
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        // 断言 商品索引重建任务的 published_by 查询值为空。
        // 核对读别名实际指向预期代际。
        // 发起显式发布并进入后续执行或恢复流程。
        // 轮询实际调度器，使当前可领取任务进入执行。
        // 核对任务已发布并记录发布事实。
        long id=ready();var command=confirm(id);db().execute("CREATE TRIGGER reject_publish_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='PRODUCT_REBUILD_PUBLISH_REQUESTED' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic publish audit rejection'; END IF; END");try{f.code(()->f.service.requestPublication(id,command),ErrorCode.DEPENDENCY_UNAVAILABLE);}finally{db().execute("DROP TRIGGER reject_publish_audit");}assertThat(f.job(id)).containsEntry("status","READY");assertThat(db().queryForObject("SELECT published_by FROM ops_product_index_rebuild WHERE id=?",Long.class,id)).isNull();aliasIs(1);begin(id);scheduler.poll();published(id);
    }
    // 构造数量相同但版本不一致的清单，验证仍不能发布。
    @Test void sameManifestCountWithWrongVersionCannotPublish()throws Exception{
        // 断言 f.job(id)含有键值 "error_code","PUBLISH_COVERAGE_INCOMPLETE"。
        // 通过实际构建流程得到 READY 任务。
        // 发起显式发布并进入后续执行或恢复流程。
        // 更新商品索引重建逐项清单的 projected_version=99，构造当前测试需要的状态或故障条件。
        // 轮询实际调度器，使当前可领取任务进入执行。
        // 核对读别名实际指向预期代际。
        // 更新商品索引重建逐项清单的 projected_version=2，构造当前测试需要的状态或故障条件。
        // 将任务的重试或租约时间调为可处理状态。
        // 核对任务已发布并记录发布事实。
        long id=ready();begin(id);db().update("UPDATE ops_product_index_rebuild_item SET projected_version=99 WHERE job_id=? AND product_id=88010001",id);scheduler.poll();aliasIs(1);assertThat(f.job(id)).containsEntry("error_code","PUBLISH_COVERAGE_INCOMPLETE");db().update("UPDATE ops_product_index_rebuild_item SET projected_version=2 WHERE job_id=? AND product_id=88010001",id);due(id);scheduler.poll();published(id);
    }
    // 另一代际已发布后，验证旧发布者的迟到请求不能改写读别名。
    @Test void lateOldPublicationCannotChangeAliasAfterAnotherGenerationHasPublished()throws Exception{
        // 通过实际构建流程得到 READY 任务。
        // 发起显式发布并进入后续执行或恢复流程。
        // 按当前租约规则领取待处理任务。
        // 绑定本次调用的参数：executor.execute(old；所属方、记录范围和预期值由当前场景明确给定。
        // 核对任务已发布并记录发布事实。
        long first=ready();begin(first);var old=leases.claim(f.namespace,"old-publisher").orElseThrow();executor.execute(old);published(first);
        // 构造 ProductRebuildCommand，显式绑定请求标识、预期版本与操作确认。
        // 通过 HTTP 取得人工核对所需的实时物理索引观察结果。
        // 轮询重建工作直到达到有界终态。
        // 发起显式发布并进入后续执行或恢复流程。
        // 轮询实际调度器，使当前可领取任务进入执行。
        // 核对任务已发布并记录发布事实。
        // 核对读别名实际指向预期代际。
        var preview=f.service.preview();long second=Long.parseLong(f.service.request(new ProductRebuildCommand(UUID.randomUUID(),preview.activeGeneration(),preview.contractFingerprint(),12,3,"REBUILD")).id());f.finish(second);begin(second);scheduler.poll();published(second);aliasIs(3);
        // 验证该故障路径被拒绝，并抛出 IllegalStateException。
        // 核对读别名实际指向预期代际。
        // 断言 active()等于 3。
        // 断言 leases.activate(old)为假。
        assertThatThrownBy(()->gateway.switchAlias(old.job())).isInstanceOf(IllegalStateException.class);aliasIs(3);assertThat(active()).isEqualTo(3);assertThat(leases.activate(old)).isFalse();
    }
    // 验证过期发布租约可无额外模型成本地恢复，旧令牌不能提交。
    @Test void expiredPublicationLeaseCanReconcileWithoutCostAndOldTokenCannotCommit()throws Exception{
        // 断言 next.token()不等于 old.token()。
        // 通过实际构建流程得到 READY 任务。
        // 发起显式发布并进入后续执行或恢复流程。
        // 按当前租约规则领取待处理任务。
        // 更新商品索引重建任务的 lease_until=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND，构造当前测试需要的状态或故障条件。
        // 断言 leases.activate(old)为假。
        // 读取或断言外部调用计数，核对重试与幂等性。
        // 绑定本次调用的参数：executor.execute(next；所属方、记录范围和预期值由当前场景明确给定。
        // 核对任务已发布并记录发布事实。
        // 断言 calls()等于 before。
        // 断言 商品索引重建任务的 publish_attempts 查询值等于 2。
        long id=ready();begin(id);var old=leases.claim(f.namespace,"lost-publication-worker").orElseThrow();db().update("UPDATE ops_product_index_rebuild SET lease_until=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE id=?",id);var next=leases.claim(f.namespace,"replacement-publication-worker").orElseThrow();assertThat(next.token()).isNotEqualTo(old.token());assertThat(leases.activate(old)).isFalse();int before=calls();executor.execute(next);published(id);assertThat(calls()).isEqualTo(before);assertThat(db().queryForObject("SELECT publish_attempts FROM ops_product_index_rebuild WHERE id=?",Integer.class,id)).isEqualTo(2);
    }
    // 让实际别名切换响应丢失，验证恢复核对不重复生成向量。
    @Test void actualAliasHttpResponseLossReconcilesWithoutAnotherEmbedding()throws Exception{
        // 通过实际构建流程得到 READY 任务。
        // 发起显式发布并进入后续执行或恢复流程。
        // 读取或断言外部调用计数，核对重试与幂等性。
        long id=ready();begin(id);int before=calls();
        // 限定本次外部资源的使用范围，退出时自动关闭资源。
        try(var proxy=new ProductPublicationResponseLossFixture()){
            // 创建 ElasticsearchProductIndexPublication，操作或观察真实测试物理索引。
            var lostResponseGateway=new ElasticsearchProductIndexPublication(proxy.client,f.indexes);
            // 组合发布租约、索引核验和别名操作，执行实际切换及结果未知恢复。
            var lostResponseExecutor=tx(new ProductPublicationExecutor(leases,lostResponseGateway,f.catalog,f.indexes,new ProductSearchIndexProperties(1,2,"ik_smart"),f.descriptor,f.properties,f.heartbeat,Clock.systemUTC()));
            // 按当前租约规则领取待处理任务。
            lostResponseExecutor.execute(leases.claim(f.namespace,"lost-response-worker").orElseThrow());
            // 断言 responseLossAliasUpdates大于零。
            // 从 proxy.aliasUpdates 读取线程安全的当前值，保存到 responseLossAliasUpdates。
            responseLossAliasUpdates=proxy.aliasUpdates.get();assertThat(responseLossAliasUpdates).isPositive();
        }
        // 断言 active()等于 1。
        // 核对读别名实际指向预期代际。
        // 断言 f.job(id)含有键值 "status","PUBLISHING"。
        // 断言 商品索引代际路由状态的 building_job_id 查询值等于 id。
        aliasIs(2);assertThat(active()).isEqualTo(1);assertThat(f.job(id)).containsEntry("status","PUBLISHING").containsEntry("error_code","PUBLISH_DEPENDENCY_UNAVAILABLE");assertThat(db().queryForObject("SELECT building_job_id FROM ops_product_index_state WHERE namespace=?",Long.class,f.namespace)).isEqualTo(id);
        // 断言 calls()等于 before。
        // 将任务的重试或租约时间调为可处理状态。
        // 组装真实索引发布服务及其事务依赖。
        // 轮询实际调度器，使当前可领取任务进入执行。
        // 核对任务已发布并记录发布事实。
        due(id);wirePublication();scheduler.poll();published(id);assertThat(calls()).isEqualTo(before);
    }
    // 并发显式发布与后台轮询，验证只发生一次别名切换和发布审计。
    @Test void concurrentExplicitPublishAndPollingProduceOneSwitchAndAudit()throws Exception{
        // 创建场景所需线程池，支持受控并发或心跳调度。
        // 通过实际构建流程得到 READY 任务。
        // 确认已读回的索引版本并推进数据库结果。
        // 创建并发信号闩以固定测试交错顺序。
        // 将本次观察结果加入集合。
        long id=ready();var command=confirm(id);var start=new CountDownLatch(1);var threads=Executors.newFixedThreadPool(2);f.threads.add(threads);
        // 断言 a.get(10,TimeUnit.SECONDS)等于 "PUBLISHING"。
        // 在指定超时内等待并发屏障或业务条件成立。
        // 返回f.service.requestPublication(id,command).status()，供场景后续操作或断言复用。
        // 向独立线程提交操作，构造并发领取、写入或权限变更的交错。
        // 释放对应信号闩，让等待线程继续处理。
        // 断言 b.get(10,TimeUnit.SECONDS)等于 "PUBLISHING"。
        Callable<String> request=()->{start.await();return f.service.requestPublication(id,command).status();};var a=threads.submit(request);var b=threads.submit(request);start.countDown();assertThat(a.get(10,TimeUnit.SECONDS)).isEqualTo("PUBLISHING");assertThat(b.get(10,TimeUnit.SECONDS)).isEqualTo("PUBLISHING");
        // 断言 calls()等于 before。
        // 读取或断言外部调用计数，核对重试与幂等性。
        // 向独立线程提交操作，构造并发领取、写入或权限变更的交错。
        // 在有限超时内取得异步结果，确保并发操作实际完成。
        // 核对任务已发布并记录发布事实。
        // 断言 操作审计记录数等于 1。
        int before=calls();var first=threads.submit(scheduler::poll);var second=threads.submit(scheduler::poll);first.get(15,TimeUnit.SECONDS);second.get(15,TimeUnit.SECONDS);published(id);assertThat(calls()).isEqualTo(before);assertThat(db().queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REBUILD_PUBLISH_REQUESTED' AND target_id=?",Integer.class,Long.toString(id))).isEqualTo(1);assertThat(db().queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REBUILD_PUBLISHED' AND target_id=?",Integer.class,Long.toString(id))).isEqualTo(1);
    }

    // READY 后新增目录商品，验证发布前必须经正常双写进入目标索引。
    @Test void newCatalogRowAfterReadyMustBeCoveredByNormalDualWriteBeforePublication()throws Exception{
        // 通过实际构建流程得到 READY 任务。
        // 发起显式发布并进入后续执行或恢复流程。
        // 读取或断言外部调用计数，核对重试与幂等性。
        long id=ready();begin(id);int before=calls();
        // 向商品写入合成前置记录，固定后续接口与事务断言的起点。
        db().update("INSERT INTO mall_product(id,product_no,category_id,brand_id,title,status,version,search_version,created_by,updated_by) SELECT 88010013,'SYNTHETIC-REBUILD-NEW',category_id,brand_id,'Synthetic new tombstone','OFF_SALE',0,0,created_by,updated_by FROM mall_product WHERE id=88010001");
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try{
            // 断言 f.job(id)含有键值 "error_code","PUBLISH_COVERAGE_INCOMPLETE"。
            // 轮询实际调度器，使当前可领取任务进入执行。
            // 核对读别名实际指向预期代际。
            scheduler.poll();aliasIs(1);assertThat(f.job(id)).containsEntry("error_code","PUBLISH_COVERAGE_INCOMPLETE");
            // 将当前商品事实写入索引代际。
            // 将任务的重试或租约时间调为可处理状态。
            // 轮询实际调度器，使当前可领取任务进入执行。
            // 核对任务已发布并记录发布事实。
            f.indexing.write(f.catalog.snapshot(88010013).orElseThrow());due(id);scheduler.poll();published(id);
            // 断言 ProductRebuildExecutionIT.es.count(r->r.index(f.namespace+"_product_v2")).count()等于 13。
            assertThat(ProductRebuildExecutionIT.es.count(r->r.index(f.namespace+"_product_v2")).count()).isEqualTo(13);
            // 断言 商品索引重建逐项清单记录数等于 12。
            assertThat(db().queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild_item WHERE job_id=?",Integer.class,id)).isEqualTo(12);
            // 断言 商品的 search_version 查询值等于 before。
            // 断言 商品的 search_version 查询值为零。
            // 断言 calls()等于 before。
            assertThat(db().queryForObject("SELECT search_version FROM mall_product WHERE id=88010013",Integer.class)).isZero();assertThat(calls()).isEqualTo(before);
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        }finally{db().update("DELETE FROM mall_product WHERE id=88010013 AND product_no='SYNTHETIC-REBUILD-NEW'");}
    }

}
